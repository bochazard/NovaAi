"""NOVA v2 decoder-only Transformer architecture.

Freshly initialized weights only. This module is intentionally separate from v1:
v1 checkpoints are not compatible with this architecture.
"""
from __future__ import annotations

import math
from dataclasses import asdict, dataclass
from typing import Optional

import torch
from torch import nn
from torch.nn import functional as F


@dataclass(frozen=True)
class NovaV2Config:
    vocab_size: int = 100_000
    context_length: int = 1024
    width: int = 768
    layers: int = 12
    query_heads: int = 12
    kv_heads: int = 4
    dropout: float = 0.0
    rope_theta: float = 10_000.0
    tie_embeddings: bool = True

    def validate(self) -> None:
        if self.vocab_size < 16 or self.context_length < 8 or self.width < 1 or self.layers < 1:
            raise ValueError("Invalid vocabulary, context, width, or layer count")
        if self.query_heads < 1 or self.kv_heads < 1:
            raise ValueError("Attention head counts must be positive")
        if not math.isfinite(self.rope_theta) or self.rope_theta <= 1:
            raise ValueError("rope_theta must be a finite value greater than 1")
        if self.width % self.query_heads:
            raise ValueError("width must be divisible by query_heads")
        if self.query_heads % self.kv_heads:
            raise ValueError("query_heads must be divisible by kv_heads")
        if (self.width // self.query_heads) % 2:
            raise ValueError("RoPE requires an even attention head dimension")
        if not 0.0 <= self.dropout < 1.0:
            raise ValueError("dropout must be in [0, 1)")


class RMSNorm(nn.Module):
    def __init__(self, width: int, eps: float = 1e-6):
        super().__init__()
        self.weight = nn.Parameter(torch.ones(width))
        self.eps = eps

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        dtype = x.dtype
        x = x.float()
        x = x * torch.rsqrt(x.pow(2).mean(dim=-1, keepdim=True) + self.eps)
        return (x * self.weight.float()).to(dtype)


def _rotate_half(x: torch.Tensor) -> torch.Tensor:
    left, right = x.chunk(2, dim=-1)
    return torch.cat((-right, left), dim=-1)


def _apply_rope(q: torch.Tensor, k: torch.Tensor, theta: float):
    # q/k: [batch, heads, sequence, head_dim]
    dim = q.size(-1)
    inv_freq = 1.0 / (theta ** (torch.arange(0, dim, 2, device=q.device).float() / dim))
    positions = torch.arange(q.size(-2), device=q.device).float()
    freqs = torch.outer(positions, inv_freq)
    emb = torch.cat((freqs, freqs), dim=-1)
    cos = emb.cos().to(q.dtype)[None, None, :, :]
    sin = emb.sin().to(q.dtype)[None, None, :, :]
    return q * cos + _rotate_half(q) * sin, k * cos + _rotate_half(k) * sin


class GQAAttention(nn.Module):
    def __init__(self, cfg: NovaV2Config):
        super().__init__()
        self.q_heads = cfg.query_heads
        self.kv_heads = cfg.kv_heads
        self.head_dim = cfg.width // cfg.query_heads
        self.dropout = cfg.dropout
        self.rope_theta = cfg.rope_theta
        self.q_proj = nn.Linear(cfg.width, self.q_heads * self.head_dim, bias=False)
        self.k_proj = nn.Linear(cfg.width, self.kv_heads * self.head_dim, bias=False)
        self.v_proj = nn.Linear(cfg.width, self.kv_heads * self.head_dim, bias=False)
        self.out_proj = nn.Linear(cfg.width, cfg.width, bias=False)

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        b, t, c = x.shape
        q = self.q_proj(x).view(b, t, self.q_heads, self.head_dim).transpose(1, 2)
        k = self.k_proj(x).view(b, t, self.kv_heads, self.head_dim).transpose(1, 2)
        v = self.v_proj(x).view(b, t, self.kv_heads, self.head_dim).transpose(1, 2)
        q, k = _apply_rope(q, k, self.rope_theta)
        # SDPA supports grouped-query attention on current PyTorch releases.
        y = F.scaled_dot_product_attention(
            q, k, v,
            is_causal=True,
            dropout_p=self.dropout if self.training else 0.0,
            enable_gqa=(self.q_heads != self.kv_heads),
        )
        y = y.transpose(1, 2).contiguous().view(b, t, c)
        return self.out_proj(y)


class SwiGLU(nn.Module):
    def __init__(self, width: int):
        super().__init__()
        hidden = int(math.ceil((8 * width / 3) / 256) * 256)
        self.gate = nn.Linear(width, hidden, bias=False)
        self.up = nn.Linear(width, hidden, bias=False)
        self.down = nn.Linear(hidden, width, bias=False)

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        return self.down(F.silu(self.gate(x)) * self.up(x))


class TransformerBlock(nn.Module):
    def __init__(self, cfg: NovaV2Config):
        super().__init__()
        self.attn_norm = RMSNorm(cfg.width)
        self.attn = GQAAttention(cfg)
        self.ffn_norm = RMSNorm(cfg.width)
        self.ffn = SwiGLU(cfg.width)
        self.dropout = nn.Dropout(cfg.dropout)

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        x = x + self.dropout(self.attn(self.attn_norm(x)))
        return x + self.dropout(self.ffn(self.ffn_norm(x)))


class NovaV2(nn.Module):
    """Pre-norm RMSNorm + RoPE + GQA + SwiGLU causal language model."""
    def __init__(self, config: NovaV2Config):
        super().__init__()
        config.validate()
        self.config = config
        self.token_embedding = nn.Embedding(config.vocab_size, config.width)
        self.layers = nn.ModuleList([TransformerBlock(config) for _ in range(config.layers)])
        self.final_norm = RMSNorm(config.width)
        self.lm_head = nn.Linear(config.width, config.vocab_size, bias=False)
        if config.tie_embeddings:
            self.lm_head.weight = self.token_embedding.weight
        self.apply(self._init_weights)
        # Re-tie after module initialization.
        if config.tie_embeddings:
            self.lm_head.weight = self.token_embedding.weight

    @staticmethod
    def _init_weights(module: nn.Module) -> None:
        if isinstance(module, (nn.Linear, nn.Embedding)):
            nn.init.normal_(module.weight, mean=0.0, std=0.02)

    def forward(
        self,
        input_ids: torch.Tensor,
        targets: Optional[torch.Tensor] = None,
        return_logits: bool = True,
        loss_chunk_size: int = 2048,
    ):
        if input_ids.ndim != 2:
            raise ValueError("input_ids must have shape [batch, sequence]")
        if input_ids.size(1) > self.config.context_length:
            raise ValueError("Input exceeds configured context length")
        if loss_chunk_size < 1:
            raise ValueError("loss_chunk_size must be positive")
        x = self.token_embedding(input_ids)
        for layer in self.layers:
            x = layer(x)
        normalized = self.final_norm(x)
        logits = self.lm_head(normalized) if return_logits else None
        loss = None
        if targets is not None:
            if targets.shape != input_ids.shape:
                raise ValueError("targets must have the same shape as input_ids")
            flat_targets = targets.reshape(-1)
            valid = flat_targets != -100
            if not torch.any(valid):
                raise ValueError("targets contain no supervised tokens")
            flat_hidden = normalized.reshape(-1, normalized.size(-1))[valid]
            flat_targets = flat_targets[valid]
            # Chunk vocabulary projection to avoid a huge [tokens, vocab] tensor.
            loss_sum = normalized.new_zeros((), dtype=torch.float32)
            for start in range(0, flat_targets.numel(), loss_chunk_size):
                end = min(start + loss_chunk_size, flat_targets.numel())
                chunk_logits = self.lm_head(flat_hidden[start:end]).float()
                loss_sum = loss_sum + F.cross_entropy(
                    chunk_logits, flat_targets[start:end], reduction="sum"
                )
            loss = loss_sum / flat_targets.numel()
        return logits, loss

    @torch.no_grad()
    def generate(self, input_ids: torch.Tensor, max_new_tokens: int = 128,
                 temperature: float = 0.8, top_k: int = 50,
                 eos_token_id: Optional[int] = None) -> torch.Tensor:
        if temperature <= 0 or top_k < 1 or max_new_tokens < 0:
            raise ValueError("Invalid generation settings")
        if eos_token_id is not None and not 0 <= eos_token_id < self.config.vocab_size:
            raise ValueError("eos_token_id is outside the vocabulary")
        was_training = self.training
        self.eval()
        try:
            for _ in range(max_new_tokens):
                context = input_ids[:, -self.config.context_length:]
                logits, _ = self(context)
                scores = logits[:, -1, :] / temperature
                k = min(top_k, scores.size(-1))
                cutoff = torch.topk(scores, k, dim=-1).values[:, -1, None]
                scores = scores.masked_fill(scores < cutoff, -torch.inf)
                next_id = torch.multinomial(F.softmax(scores, dim=-1), num_samples=1)
                input_ids = torch.cat((input_ids, next_id), dim=1)
                if eos_token_id is not None and torch.all(next_id == eos_token_id):
                    break
            return input_ids
        finally:
            self.train(was_training)

    def parameter_count(self) -> int:
        return sum(p.numel() for p in self.parameters())

    def checkpoint_config(self) -> dict:
        return asdict(self.config)
