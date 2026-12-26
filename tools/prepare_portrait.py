"""Convert Google's MediaPipe SelfieSegmenter square float16 model for standard TFLite.
Run with Python, numpy, flatbuffers and tflite 2.18.0. Only needed to regenerate assets.
"""
import hashlib
import struct
from pathlib import Path
from urllib.request import urlopen
import numpy as np
import tflite

url = "https://storage.googleapis.com/mediapipe-models/image_segmenter/selfie_segmenter/float16/latest/selfie_segmenter.tflite"
source = Path("out/selfie.tflite")
data = bytearray(source.read_bytes() if source.exists() else urlopen(url, timeout=30).read())
if hashlib.sha256(data).hexdigest() != "191ac9529ae506ee0beefa6b2c945a172dab9d07d1e802a290a4e4038226658b":
    raise ValueError("Unexpected model version")
model = tflite.Model.GetRootAs(data)
graph = model.Subgraphs(0)
# Expose the last 128x128 feature map. Posters.java executes the unsupported
# 2x2 stride-2 transpose convolution and final sigmoid using the original weights.
assert model.OperatorCodes(graph.Operators(244).OpcodeIndex()).CustomCode() == b"Convolution2DTransposeBias"
graph.OutputsAsNumpy()[0] = 245
struct.pack_into("<I", data, graph._tab.Vector(graph._tab.Offset(10)) - 4, 242)
weights = b"".join(model.Buffers(i).DataAsNumpy().view("<f2").astype("<f4").tobytes() for i in (112,113))
assert len(weights) == 65*4
assets = Path("app/src/main/assets")
(assets / "portrait.tflite").write_bytes(data)
(assets / "portrait-head.bin").write_bytes(weights)
