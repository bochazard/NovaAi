import json
import sys
import tempfile
import unittest
from unittest.mock import patch
from pathlib import Path

import torch

sys.path.insert(0, str(Path(__file__).parent))
from nova_v2 import NovaV2, NovaV2Config
from train_nova_v2 import PackedTextDataset
from evaluate_nova_v2 import normalize_answer


class FakeTokenizer:
    def eos_id(self):
        return 1

    def encode(self, text, out_type=int):
        return [ord(char) % 100 + 2 for char in text]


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


    def test_chunked_masked_loss_matches_full_cross_entropy(self):
        ids = torch.randint(0, self.config.vocab_size, (2, 12))
        targets = torch.randint(0, self.config.vocab_size, (2, 12))
        targets[:, :4] = -100
        logits, full_loss = self.model(ids, targets)
        _, chunked_loss = self.model(ids, targets, return_logits=False, loss_chunk_size=3)
        self.assertIsNone(self.model(ids, targets, return_logits=False)[0])
        self.assertTrue(torch.allclose(full_loss, chunked_loss, atol=1e-6))
        self.assertEqual(tuple(logits.shape), (2, 12, self.config.vocab_size))

    def test_loss_rejects_batch_without_supervised_targets(self):
        ids = torch.randint(0, self.config.vocab_size, (1, 5))
        targets = torch.full_like(ids, -100)
        with self.assertRaisesRegex(ValueError, "no supervised tokens"):
            self.model(ids, targets, return_logits=False)


    def test_generation_stops_on_eos(self):
        ids = torch.randint(0, self.config.vocab_size, (1, 5))
        eos_id = 7
        with patch("torch.multinomial", return_value=torch.tensor([[eos_id]])):
            result = self.model.generate(ids.clone(), max_new_tokens=10, top_k=5, eos_token_id=eos_id)
        self.assertEqual(tuple(result.shape), (1, 6))
        self.assertEqual(int(result[0, -1]), eos_id)

    def test_benchmark_answer_normalization(self):
        self.assertEqual(normalize_answer("  The Answer: 4!  "), "the answer 4")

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

    def test_instruction_dataset_masks_prompt_and_trains_response(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "sft.jsonl"
            record = {"prompt": "Say hello", "response": "Hello there"}
            path.write_text(json.dumps(record) + "\n", encoding="utf-8")
            tokenizer = FakeTokenizer()
            dataset = PackedTextDataset([path], tokenizer, context=128)
            x, y = dataset[0]
            prefix = "### Instruction:\nSay hello\n### Response:\n"
            prefix_len = len(tokenizer.encode(prefix, out_type=int))
            self.assertTrue(torch.all(y[:prefix_len - 1] == -100).item())
            self.assertNotEqual(int(y[prefix_len - 1]), -100)
            self.assertEqual(dataset.prompt_response_records, 1)

    def test_long_instruction_does_not_create_empty_loss_chunks(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "long.jsonl"
            path.write_text(json.dumps({
                "prompt": "long " * 30,
                "response": "answer",
            }) + "\n", encoding="utf-8")
            dataset = PackedTextDataset([path], FakeTokenizer(), context=16)
            self.assertGreater(len(dataset), 0)
            for _, targets in dataset:
                self.assertTrue(torch.any(targets != -100).item())

    def test_invalid_instruction_record_is_rejected(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / "bad.jsonl"
            path.write_text(json.dumps({"prompt": "missing response"}) + "\n", encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "prompt/response"):
                PackedTextDataset([path], FakeTokenizer(), context=32)


if __name__ == "__main__":
    unittest.main()
