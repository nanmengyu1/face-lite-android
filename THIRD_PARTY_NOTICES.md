# Third-Party Notices

The Android application and report documentation use the following upstream
projects.

## SCRFD / InsightFace

- Source: https://github.com/deepinsight/insightface
- Local usage: SCRFD-500M-KPS detection model, decode logic and preprocessing.
- License copy: `third_party/licenses/SCRFD-LICENSE`

## EdgeFace

- Source: https://github.com/otroshi/edgeface
- Copyright: Anjith George, Christophe Ecabert, Hatef Otroshi Shahreza,
  Ketan Kotwal and Sébastien Marcel, Idiap Research Institute.
- License: BSD 3-Clause.
- License copy: `third_party/licenses/EDGEFACE-LICENSE`

## Silent-Face-Anti-Spoofing

- Source: https://github.com/minivision-ai/Silent-Face-Anti-Spoofing
- Local usage: MiniFASNetV2 architecture, weights and liveness preprocessing.
- License: Apache License 2.0.
- License copy: `third_party/licenses/MINIFAS-LICENSE`

## AndroidX and ONNX Runtime

AndroidX CameraX and ONNX Runtime are consumed as Maven dependencies. Their
license files are included by the dependency artifacts and must be checked when
distributing the APK outside the course.

The model files are not committed to Git. Use the project scripts and the
upstream project terms to obtain them.
