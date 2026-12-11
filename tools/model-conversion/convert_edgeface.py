"""Convert the official EdgeFace-XXS checkpoint to ONNX."""

import argparse
import hashlib
import sys
import tempfile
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
    parser.add_argument(
        "--precision",
        choices=("fp32", "fp16"),
        default="fp32",
        help="Output precision. FP16 keeps public input/output tensors as FP32.",
    )
    args = parser.parse_args()

    sys.path.insert(0, str(args.upstream.resolve()))
    from backbones import get_model

    model = get_model("edgeface_xxs")
    state = torch.load(args.checkpoint, map_location="cpu")
    model.load_state_dict(state)
    model.eval()

    dummy = torch.zeros(1, 3, 112, 112)
    with torch.no_grad():
        expected = model(dummy).cpu().numpy()

    args.output.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as temporaryDirectory:
        fp32Path = (
            args.output
            if args.precision == "fp32"
            else Path(temporaryDirectory) / "edgeface_xxs_fp32.onnx"
        )
        torch.onnx.export(
            model,
            dummy,
            str(fp32Path),
            input_names=["input"],
            output_names=["embedding"],
            opset_version=17,
            do_constant_folding=True,
            dynamo=False,
        )
        onnx.checker.check_model(str(fp32Path))

        session = ort.InferenceSession(
            str(fp32Path),
            providers=["CPUExecutionProvider"],
        )
        actual = session.run(
            None,
            {session.get_inputs()[0].name: dummy.numpy()},
        )[0]
        difference = float(np.max(np.abs(expected - actual)))
        if difference > 1e-5:
            raise RuntimeError(f"FP32 ONNX output mismatch: {difference}")

        if args.precision == "fp16":
            try:
                import onnxconverter_common
                from onnxconverter_common import float16
            except ImportError as error:
                raise RuntimeError(
                    "FP16 conversion requires onnxconverter-common"
                ) from error
            converted = float16.convert_float_to_float16(
                onnx.load(str(fp32Path)),
                keep_io_types=True,
            )
            onnx.checker.check_model(converted)
            onnx.save(converted, str(args.output))

    digest = hashlib.sha256(args.output.read_bytes()).hexdigest().upper()
    print(
        f"output={args.output} precision={args.precision} "
        f"size={args.output.stat().st_size} sha256={digest} "
        f"fp32_max_abs_diff={difference}"
    )


if __name__ == "__main__":
    main()
