# 上游版本锁定记录

锁定日期：2026-12-04

本文件记录生成当前 ONNX 模型所需的上游源码、权重、归档和哈希。获取或重新转换模型时必须使用这里记录的固定版本，不得直接使用可移动的 `main` 或 `master` 分支。

## EdgeFace-XXS

| 项目 | 记录 |
|---|---|
| 仓库 | `otroshi/edgeface` |
| 仓库地址 | https://github.com/otroshi/edgeface |
| 默认分支 | `main` |
| 固定 commit | `ba955538e06a03249ce4f6a3217a1031b44b631f` |
| commit 日期 | 2026-10-29 17:50:34 UTC |
| 归档地址 | `https://codeload.github.com/otroshi/edgeface/zip/ba955538e06a03249ce4f6a3217a1031b44b631f` |
| 归档 SHA-256 | `5F4064DE8390B279CBEF7AAD25602DF26980273CD837E977F0B21A0194E4B160` |
| 权重文件 | `checkpoints/edgeface_xxs.pt` |
| 权重大小 | 5,032,125 bytes |
| 权重 SHA-256 | `5B6BAC48EA660ACA185BE8A8AC934DB2093B51259461721DA53C468230BC24C9` |
| 许可证 | BSD 3-Clause |
| 许可证副本 | `third_party/licenses/EDGEFACE-LICENSE` |
| 输出模型 | `app/src/main/assets/models/edgeface_xxs.onnx` |
| ONNX SHA-256 | `F66F7DE60BB202170E5580CE463AD32D77EFBC0F26F3802CBBC0C74DF094E5E6` |

GitHub License API 对该仓库返回 `NOASSERTION`，但固定 commit 中的 `LICENSE` 文件和本地许可证副本均明确标识为 BSD 3-Clause License。

## MiniFASNetV2

| 项目 | 记录 |
|---|---|
| 仓库 | `minivision-ai/Silent-Face-Anti-Spoofing` |
| 仓库地址 | https://github.com/minivision-ai/Silent-Face-Anti-Spoofing |
| 默认分支 | `master` |
| 固定 commit | `b6d5f04ad78778917853b25c778acef6d5626d15` |
| commit 日期 | 2020-08-05 05:53:18 UTC |
| 归档地址 | `https://codeload.github.com/minivision-ai/Silent-Face-Anti-Spoofing/zip/b6d5f04ad78778917853b25c778acef6d5626d15` |
| 归档 SHA-256 | `801E5AFC49C587566EA55833D47C7C9EC12A7B5823031C4EECD6C6CA99131474` |
| 权重文件 | `resources/anti_spoof_models/2.7_80x80_MiniFASNetV2.pth` |
| 权重大小 | 1,849,453 bytes |
| 权重 SHA-256 | `A5EB02E1843F19B5386B953CC4C9F011C3F985D0EE2BB9819EEA9A142099BEC0` |
| 许可证 | Apache-2.0 |
| 许可证副本 | `third_party/licenses/MINIFAS-LICENSE` |
| 输出模型 | `app/src/main/assets/models/minifasnetv2.onnx` |
| ONNX SHA-256 | `BBF14A0F3FFAEE0084F2EF8084591A6AB6800BE10ED2992FD255C1DFDC33518B` |

## SCRFD-500M-KPS

| 项目 | 记录 |
|---|---|
| 仓库 | `deepinsight/insightface` |
| 仓库地址 | https://github.com/deepinsight/insightface |
| 发布版本 | `v0.7` |
| 发布时间 | 2023-04-02 07:43:27 UTC |
| 发布包 | `buffalo_s.zip` |
| 下载地址 | `https://github.com/deepinsight/insightface/releases/download/v0.7/buffalo_s.zip` |
| 发布包大小 | 127,607,557 bytes |
| 发布包 SHA-256 | `D85A87F503F691807CD8BB97128BDF7A0660326CD9CD02657127FA978BAB8B5E` |
| 模型文件 | `det_500m.onnx` |
| 模型大小 | 2,524,817 bytes |
| 模型 SHA-256 | `5E4447F50245BBD7966BD6C0FA52938C61474A04EC7DEF48753668A9D8B4EA3A` |
| 许可证 | InsightFace 仓库内 SCRFD 许可证 |
| 许可证副本 | `third_party/licenses/SCRFD-LICENSE` |

## 复现命令

准备并校验两个固定 commit 的上游归档和权重，不执行转换：

```powershell
.\scripts\fetch_convert_aux_models.ps1 -PrepareOnly
```

准备并执行 EdgeFace 与 MiniFASNetV2 转换：

```powershell
.\scripts\fetch_convert_aux_models.ps1 -PythonExe python
```

获取、校验并安装 SCRFD：

```powershell
.\scripts\fetch_scrfd_model.ps1
```

核对输出模型哈希：

```powershell
Get-FileHash .\app\src\main\assets\models\*.onnx -Algorithm SHA256
```

归档和上游源码保存在被 Git 忽略的 `.downloads`、`.tools/upstream-pinned` 目录中；本文件只提交版本标识和校验值。
