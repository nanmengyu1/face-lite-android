"""Convert the official 2.7x MiniFASNetV2 checkpoint to ONNX."""

import argparse
import sys
from collections import OrderedDict
from pathlib import Path

import numpy as np
import onnx
import onnxruntime as ort
import torch


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--upstream", type=Path, required=True)
    parser.add_argument("--checkpoint", type=Path, required=True)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()

    sys.path.insert(0, str(args.upstream.resolve()))
    from src.model_lib.MiniFASNet import MiniFASNetV2

    model = MiniFASNetV2(
        embedding_size=128,
        conv6_kernel=(5, 5),
    )
    raw_state = torch.load(args.checkpoint, map_location="cpu")
    state = OrderedDict(
        (key[7:] if key.startswith("module.") else key, value)
        for key, value in raw_state.items()
    )
    model.load_state_dict(state)
    model.eval()

    dummy = torch.zeros(1, 3, 80, 80)
    with torch.no_grad():
        expected = model(dummy).cpu().numpy()

    args.output.parent.mkdir(parents=True, exist_ok=True)
    torch.onnx.export(
        model,
        dummy,
        str(args.output),
        input_names=["input"],
        output_names=["logits"],
        opset_version=17,
        do_constant_folding=True,
        dynamo=False,
    )
    onnx.checker.check_model(str(args.output))

    session = ort.InferenceSession(
        str(args.output),
        providers=["CPUExecutionProvider"],
    )
    actual = session.run(
        None,
        {session.get_inputs()[0].name: dummy.numpy()},
    )[0]
    difference = float(np.max(np.abs(expected - actual)))
    if difference > 1e-5:
        raise RuntimeError(f"ONNX output mismatch: {difference}")
    print(f"output={args.output} max_abs_diff={difference}")


if __name__ == "__main__":
    main()
