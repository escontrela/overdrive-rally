import importlib.util
import unittest
from pathlib import Path


MODULE_PATH = Path(__file__).with_name("prepare_ove40_engine_loops.py")
SPEC = importlib.util.spec_from_file_location("prepare_ove40_engine_loops", MODULE_PATH)
MODULE = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(MODULE)


class CrossfadeLoopTest(unittest.TestCase):
    def test_crossfade_removes_the_duplicate_tail_and_is_continuous(self):
        source = [(frame, frame) for frame in range(10_000)]
        output = MODULE.crossfade_loop(source, 100)

        self.assertEqual(len(source) - 100, len(output))
        self.assertEqual(source[100], output[0])
        self.assertEqual(source[99], output[-1])
        self.assertEqual(1, output[1][0] - output[0][0])
        self.assertEqual(1, output[0][0] - output[-1][0],
                         "loop end must return to its head without a seam jump")
        self.assertEqual(source[-100], output[-100],
                         "crossfade begins at the original tail without an onset jump")


if __name__ == "__main__":
    unittest.main()
