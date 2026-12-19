import sys
import unittest
from pathlib import Path

import torch

sys.path.insert(0, str(Path(__file__).parent))
from nova_v2 import NovaV2, NovaV2Config


class NovaV2Tests(unittest.TestCase):
    def setUp(self):
        self.config = NovaV2Config(
            vocab_size=128, context_length=32, width=64,
            layers=2, query_heads=4, kv_heads=2, dropout=0.0,
        )
        self.model = NovaV2(self.config)

    def test_forward_and_loss_shapes(self):
        ids = torch.randint(0, self.config.vocab_size, (2, 12))
        logits, loss = self.model(ids, ids)
        self.assertEqual(tuple(logits.shape), (2, 12, self.config.vocab_size))
        self.assertEqual(loss.ndim, 0)
        self.assertTrue(torch.isfinite(loss).item())

    def test_generation_preserves_prompt(self):
        ids = torch.randint(0, self.config.vocab_size, (1, 5))
        result = self.model.generate(ids.clone(), max_new_tokens=3, top_k=5)
        self.assertEqual(tuple(result.shape), (1, 8))
        self.assertTrue(torch.equal(result[:, :5], ids))

    def test_context_limit(self):
        ids = torch.randint(0, self.config.vocab_size, (1, 33))
        with self.assertRaises(ValueError):
            self.model(ids)

    def test_parameter_count_and_tied_embeddings(self):
        self.assertEqual(
            self.model.token_embedding.weight.data_ptr(),
            self.model.lm_head.weight.data_ptr(),
        )
        self.assertEqual(self.model.parameter_count(),
                         sum(p.numel() for p in self.model.parameters()))

    def test_invalid_gqa_ratio(self):
        bad = NovaV2Config(vocab_size=128, width=64, query_heads=4, kv_heads=3)
        with self.assertRaises(ValueError):
            bad.validate()


if __name__ == "__main__":
    unittest.main()
