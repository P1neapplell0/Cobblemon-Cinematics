# 过场动画背景重制预览

用支持 WebGL 的浏览器直接打开 `cinematic-review.html`（保持 `media/`、`model-renderer.js`、`bg-helpers.js`、`bg-scenes.js` 相对路径即可，无需启动 Minecraft 或本地服务器）。

- **7 段演出**：训练师对决 (VS)、传说遭遇 (Wild)、徽章获得 (Badge)、超级进化 (Mega)、极巨化 / 超极巨化 (Dynamax / G-Max)、Z 招式 (Z-Power)、太晶化 (Tera)。
- **保留内容**：所有宝可梦 3D 模型与原版骨骼吼叫 (`cry`)、玩家持球挥手与伸手动作、超梦剪影滑入揭晓、徽章弹入旋转及全部游戏音轨。
- **重制内容**：参考宝可梦正作重绘 7 套背景、光效、铭牌与转场（移除旧版扫描线和 HUD 边框）。

此目录仅作设计预览，不参与模组构建。

## 战斗相机遮挡模拟 / Battle camera occlusion simulation

`./gradlew checkBattleSightlines --offline` runs the production sightline
sampler against a synthetic Minecraft voxel scene. Cases include open ground,
a double-wall partition, a doorway, low ceilings, partial blocks, and a
battle midpoint inside a wall. It does not launch Minecraft, edit saves, or
validate translucent mesh rendering. The checks also run as part of `build`.
