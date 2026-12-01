# Changelog

All notable changes to Cobblemon Cinematics are documented here.

## [1.5.1]

### Fixed

- Trainer VS intros now show both sides' trainer lineups, with space for up to three trainers per side. Nameplate text draws in front of the models and scales to fit long names.

### Added

- Added `/cobblemoncinematics test battle_intro doubles` and `/cobblemoncinematics test battle_intro triples` to preview two or three trainers per side.

## [1.5.0] - 2026-12-01

### Added

- Redesigned all seven existing cinematics (Trainer VS, Wild/Legendary Encounter, Badge Award, Mega Evolution, Dynamax / Gigantamax, Z-Power, and Terastallization) with a custom GLSL `#version 150` core backdrop shader (`cinematic_backdrop`) and a dedicated GPU vector/additive-glow canvas (`CinematicCanvas`), preserving all Pokémon 3D models, skeletal cries, player animations, and game audio cues.
- Replaced the tilted italic `VS` graphic in Trainer VS intros with a centered, upright vector metallic `VS` crest.
- Added a three-act mainline-inspired **Hall of Fame** cinematic (`HallOfFameRenderer`, `HallOfFameCinematicManager`, `HallOfFameCinematicScreen`) supporting 1–6 party Pokémon:
  - **Act 1**: Celestial sanctuary dome, golden laurel title, and sequential 1–6 Poké Ball registration pedestal with rising light beams.
  - **Act 2**: Individual party roll-call with primary-type shader tinting, soft translucent background watermark silhouette, circular spotlight dais, live 3D Pokémon cry playback, and an official registration card (Poké Ball progress pips, display name, species, level, gender, elemental type pills, OT, date, and Champion Ribbon seal).
  - **Act 3**: Dynamic 1–6 Pokémon tiered V-formation group portrait around the local player in a celebratory Champion pose, tumbling confetti, and commemorative plaque.
- Added public code APIs (`HallOfFameApi`, `HallOfFameCinematicManager`) and an optional NeoForge S2C payload (`HallOfFameCinematicPayload`) with no hard-coded automatic trigger. Calling without Pokémon arguments automatically uses the player's current Cobblemon party.
- Added client debug command `/cobblemoncinematics test hall_of_fame [pokemon_1 .. pokemon_6]` (defaults to the player's current party when no species arguments are given) and integrated `HALL_OF_FAME` into `CinematicTestController`.
- Added dedicated Hall of Fame ceremonial Ogg Vorbis audio cues (`hof_open`, `hof_ball`, `hof_solo`, `hof_finale`) matching the HTML design preview chords and pitches.
- Added public static cinematic state API (`CinematicState.isPlayingCinematic`, `CinematicState.isPlaying()`, and `CinematicState.getActiveType()`) so other mods can detect active cinematics and hide conflicting HUDs.

### Fixed

- Blended the sanctuary backdrop shader back over the Act 2 background watermark Pokémon so cutout/opaque entity render layers appear as a true soft translucent ghost (~13% visibility).
- Removed sub-rectangle scissor boxes in Hall of Fame entity rendering, added per-layer Z separation and height/width headroom scaling so oversized Pokémon and wings/tails are never clipped.
- Fixed Hall of Fame Pokémon cries not being audible by initializing entity aspects/delegates, positioning temporary display entities at the player's coordinates for positional Bedrock sound keyframes, and falling back to species cry UI playback when an animation omits sound keyframes.

### Verification

- `./gradlew compileKotlin compileJava processResources jar --no-daemon` and `git diff --check` pass, producing `cobblemoncinematics-neoforge1.21.1-1.5.0.jar`.
- Verified `cinematic_backdrop.vsh` / `cinematic_backdrop.fsh` compilation, linking, uniform binding, and offscreen rendering across all 8 scenes on OpenGL Core Profile.

## [1.4.0] - 2026-11-18

- Added support for Cobblemon 1.8.x while retaining support for 1.7.3 on NeoForge for Minecraft 1.21.1; development now uses Cobblemon 1.8.4.
- Updated the optional Mega Showdown development fixture to the build for Cobblemon 1.8.4.
- Redesigned seven in-game cinematics with native animated backgrounds, including the red/blue trainer VS, wild encounter, badge award, Mega Evolution, Dynamax, Z-Power, and Terastallization.
- Gimmick reveals follow synchronized Pokémon aspects. Forms without a dedicated cry animation can use their species cry. The in-game test sequence now includes wild encounters.

### Battle camera and indoor occlusion

- Fixed the local trainer disappearing during in-battle Mega Evolution. Battle-camera hiding now applies only to the world render pass. The local player and vanilla ground shadow are hidden together only when the avatar crosses the view to a framed Pokémon.
- Gimmick cinematics retain the real player renderer and its equipment and companion layers, including Mega bracelets and shoulder Pokémon. The reach pose is applied immediately before drawing the player and its layers, then restored after the shot.
- Hide the overhead Pokémon name and level in gimmick close-ups without changing world labels or the battle HUD.
- Gimmick models use a dedicated GUI depth band with compressed depth but unchanged on-screen scale. Removed the center-half scissor so wings and other wide geometry can extend across the frame.

- Replaced continuous orbiting with a steadier two-Pokémon shot and subtle camera drift. Attack and target shots now ease into a closer angle with a small push-in.
- The camera looks for a clearer nearby angle, pulls in when blocked by geometry, and waits briefly before easing back out. If the center between the Pokémon lies inside a wall, the wide shot tries a clear anchor toward either Pokémon before falling back.
- Replaced the wide fade cones with a bounded, optional fallback. The camera now samples each framed Pokémon's center and silhouette and can detect multiple layers along the same line of sight. This catches thick partitions and doorposts that occlude part of the model while leaving its center visible. A single peripheral graze does not trigger a fade.
- Sightline checks use Minecraft's block shapes and honor the configured floor margin. Scanning stops after four hits per ray, with at most 16 new or ongoing fade targets selected per tick across all subjects. Persistent blockers become translucent in steps, and a short hold prevents immediate fade reversal when a ray briefly clears.
- Chunk compilation uses one fade snapshot for the entire section. Faded blocks no longer count as solid in chunk visibility calculations, and models keep their original model-layer selection while their faded vertices are written to the translucent buffer.
- Turning off `battleOcclusion.enabled` disables only the block fade; collision avoidance and shot selection remain active. The old cone parameters are no longer used.

### Verification

- `./gradlew build --offline` and `git diff --check` pass. The 16-case camera geometry regression suite also runs independently via `./gradlew checkBattleSightlines --offline`.
- Cases cover open ground, two-layer partitions, the wall-depth limit, a camera close to the wall, low ceilings, floor protection, clear doorways, peripheral grazing, removal of an obstruction, a midpoint inside the wall, partial silhouette occlusion, slabs, and avatar placement in front of, beside, and behind the Pokémon, including subjects behind the camera. These checks cover sightline and anchor geometry; in-game translucency and camera feel still need visual verification.

## [1.3.1] - 2026-09-09

### Changed

- The battle camera no longer reacts to walls at all. It keeps its framing distance and angle, so the camera can end up inside or behind a wall instead of being pushed away from it.
- Removed the wall-aware shot selection that scored alternate yaw and pitch angles for clearance and line of sight. That is what made the camera swing away from a wall instead of passing through it.
- The blocks between the battle camera and the fight now fade out over a beam shaped like a torch: a cone opening from the camera that stops at its target and falls off softly at its rim, so the opening has no hard edge. Its core is fully clear, everything past the target renders completely normally, and the ground it stands on is never touched. One beam is cast per subject, so a Pokemon or trainer standing inside a building still gets cleared while the camera is out in the open behind it.
- Faded blocks still cull against each other, so a fading wall stays a single surface rather than a mess of unlit inner faces, and they are reported as air to their unfaded neighbours so those emit the faces that were culled against them - which is what makes the opening see-through.
- Added a `battleOcclusion` config group. The beam is on by default and can be turned off, and its angle, rim softness, depth fade and floor margin are configurable. Turning it off falls back to the original shot selection, which re-aims the camera at an angle that is not blocked instead of pulling the boom into the wall.

### Verification

- `./gradlew build` passes successfully.
- Wall, corner, and low-ceiling scenes still need in-game visual verification, including the chunk-rebuild cost while the camera moves behind walls.

## [1.3.0] - 2026-08-30

### Added

- Added staged Mega Showdown presentations with trainer victory poses and delayed Pokemon reveals.
- Added optional species IDs to the four gimmick test commands, allowing a specific client-side Pokemon to be previewed instead of the default Pikachu.

### Changed

- Updated gimmick presentations to advance Cobblemon poser animations during the cinematic and use the active battle presentation flow for Pokemon reveals and cries.

### Verification

- `./gradlew build` and `git diff --check` pass successfully.

## [1.2.0] - 2026-08-11

### Added

- Added wild-Pokemon battle introductions using the actual opposing Pokemon models and names. Species whitelists and blacklists directly control which wild encounters receive an intro, with legendary and mythical species selected by default.
- Added Trainer NPC intro whitelists and blacklists based on `NPCEntity.resourceIdentifier`; all NPCs are allowed by default and blacklists take priority.
- Added complete client-side test commands for Trainer intros, badge acquisition, Mega Evolution, Dynamax, Z-Moves, Terastallization, and sequential playback. Tests use simulated Trainer, item, and Pokemon inputs and do not require a battle GUI or Mega Showdown installation.
- Added layered, timed sound sequences for Trainer intros and all optional Mega Showdown presentations using existing Minecraft and Cobblemon sound events.

### Changed

- Reworked Mega Showdown presentation actors to use a client-only Cobblemon standard NPC proxy with the native `win` animation, eliminating the vanilla player arm-swing fallback. Pokemon cry playback now uses each rendered species' `PokemonClientDelegate` CryProvider and waits for model initialization before triggering the animation or sound.
- Reorganized the client configuration into `general`, `battleIntro`, `battleCamera`, `megaShowdown`, and `badges` TOML groups. Existing flat 1.1.x configuration keys are replaced with grouped defaults and must be customized again after upgrading.
- Removed the separate `wildBattleIntros` toggle; `battleIntro.wildPokemonWhitelist` and `battleIntro.wildPokemonBlacklist` are now the sole controls for wild intros.
- Reworked battle-camera framing around all active Pokemon using their bounding boxes, current FOV, display aspect ratio, and the actual framing pivot.
- Added environment-aware camera positioning that scores alternate yaw and pitch candidates for clearance and subject visibility while retaining Minecraft's native collision rays as the final safeguard.
- Made collision pull-back smooth while keeping inward collision response immediate, reducing camera popping without allowing wall clipping.
- Scaled intro models to their allocated screen region using entity width and height so oversized Pokemon remain fully visible in single and double presentations.
- Normalized the badge-acquisition audio from approximately -29.7 LUFS to -14.0 LUFS while retaining peak headroom.

### Fixed

- Kept the NeoForge mod metadata version SemVer-compatible while applying the `neoforge1.21.1` platform marker only to the JAR filename, fixing `runClient` startup rejection.
- Kept the dynamic-camera key hint visible during battles even when the camera is disabled, allowing players to discover how to re-enable it.
- Prevented the battle-intro sound-delay filter from swallowing the cinematic's own audio and replaced the inaudible Z-Move cue with a multi-stage activation sequence.
- Fixed wild battles entering the Trainer-intro path and producing an empty presentation without a Pokemon model.
- Continued tracking a fainted Pokemon while its exact UUID remains in the rendered entity list. When one side disappears, the camera never falls back to nearby or name-matched Pokemon, preventing end-of-battle camera flight.

### Verification

- `./gradlew build` and `git diff --check` pass successfully.
- Client initialization and automatic grouped-config correction were verified without Badge Box, Cobblemon Pokemon Badges, Mega Showdown, or Accessories installed.

## [1.1.4] - 2026-08-06

### Fixed

- Restricted the battle-camera toggle key to active Cobblemon battle screens, preventing chat and unrelated screens from changing camera state.

### Verification

- `./gradlew build` passes successfully.

## [1.1.3] - 2026-08-06

### Fixed

- Isolated one-time badge cinematic progress per singleplayer save or multiplayer server and player, so badges obtained in one save no longer suppress the cinematic in another save.

### Verification

- `./gradlew build` passes successfully.

## [1.1.2] - 2026-08-06

### Fixed

- Fixed the badge acquisition sound playing at one quarter of its intended volume by passing the UI sound volume explicitly.

### Verification

- `./gradlew build` passes successfully.

## [1.1.1] - 2026-08-06

### Added

- Added the `pauseDuringCinematics` option to control whether supported cinematic screens pause the game world.

### Fixed

- Fixed the battle-camera key toggle not being handled reliably while the Cobblemon battle screen was focused.
- Fixed duplicate Trainer panels when both double-battle participants resolve to the same NPC or player.

### Verification

- `./gradlew build` passes successfully.

## [1.1.0] - 2026-08-04

### Added

- Expanded the initial 1.0.0 release with additional battle presentation and compatibility features.
- Added procedural Trainer battle introductions with NPC model rendering, names, flashes, backgrounds, and send-out animation support.
- Added double-battle introductions that present two opposing Trainers in a split layout with independent names, palettes, and staggered animations.
- Added smooth directed battle camera movement with native Minecraft camera collision handling.
- Added automatic third-person switching during battle camera sequences and restoration of the player's previous perspective afterward.
- Added dynamic battle-camera key hints that read the player's current key binding.
- Added configurable badge-item detection using exact item IDs, regular expressions, and item tags.
- Added default badge matching rules for Badge Box and Cobblemon Pokemon Badges items without requiring either mod.
- Added procedural badge-acquisition cinematics using the actual badge item model, code-drawn effects, screen overlay support, and configurable sound playback.
- Added optional Mega Showdown compatibility for Mega Evolution, Dynamax, Z-Moves, and Terastallization cinematics.
- Added independent client configuration toggles for each battle, badge, camera, and Mega Showdown feature.
- Added English and Simplified Chinese localization for the new controls, messages, and cinematic titles.
- Added README documentation covering installation, configuration, compatibility, and development commands.

### Fixed

- Prevented the battle camera from selecting unrelated or defeated Pokemon after a battle target faints.
- Prevented camera movement from jumping when active Pokemon entities disappear during battle cleanup.
- Added interpolation for camera position, yaw, pitch, and distance to make automated movement smoother.
- Fixed the final-frame cinematic text fade so titles do not briefly flash before disappearing.
- Kept first-person player arms out of battle intro camera shots by switching to third person during the sequence.
- Synchronized the second Trainer's NPC send-out animation with its delayed double-battle entrance.
- Kept optional badge and Mega Showdown integrations from becoming hard dependencies.

### Verification

- `./gradlew clean build` passes successfully.
- Client startup was verified both with optional integrations installed and with Badge Box, Cobblemon Pokemon Badges, Mega Showdown, and Accessories excluded.

## 简体中文摘要

### 1.5.1

- 修复多训练师对战开场的排位，PK 画面展示双方训练师，每侧最多三名。名牌文字绘制在模型上方，长名字会缩放至名牌内。
- 新增 `/cobblemoncinematics test battle_intro doubles` 和 `/cobblemoncinematics test battle_intro triples`，分别预览双方各两名和各三名训练师的阵容。

### 1.5.0

- 基于自定义 GLSL `#version 150` 核心背景着色器（`cinematic_backdrop`）与 GPU 矢量/加法辉光渲染层（`CinematicCanvas`），参考宝可梦正作全面重制 7 段原有过场背景（训练师对决、传说遭遇、徽章获得、超级进化、极巨/超极巨化、Z 招式、太晶化），完整保留所有宝可梦 3D 模型、原版骨骼吼叫、玩家动作与游戏音轨，并修正训练师 PK 界面 `VS` 字样歪斜问题。
- 新增三幕式正作风格 **登入名人堂（Hall of Fame）** 过场动画，自适应 1–6 只队伍规模：
  - **第一幕**：圣殿穹顶、月桂花环标题与 1–6 颗宝可梦球逐颗点亮升光的登录台。
  - **第二幕**：宝可梦逐一登堂，背景融合主属性色相并叠加淡化大画幅背景重影、聚光登堂台、原版骨骼吼叫与右侧官方登录卡（精灵球进度灯、名称/物种/等级/性别/双属性标签、OT、日期及冠军奖章）。
  - **第三幕**：1–6 只队伍动态阶梯 V 字队形与冠军玩家举手欢呼合影、全屏彩纸庆典与底栏冠军铭牌。
- 预留无自动触发绑定、可供外部模组或脚本直接调用的代码接口（`HallOfFameApi`、`HallOfFameCinematicManager` 及可选服务端同步包 `HallOfFameCinematicPayload`）；不传宝可梦参数时默认读取玩家当前 Cobblemon 队伍播放。
- 新增调试命令 `/cobblemoncinematics test hall_of_fame [宝可梦1..宝可梦6]`（不带参数直接以当前队伍播放），并接入测试控制器。
- 配套制作并注册与 HTML 预览一致的名人堂典礼音效（`hof_open`、`hof_ball`、`hof_solo`、`hof_finale`）；新增公开静态状态接口 `CinematicState`（`isPlayingCinematic` 字段、`isPlaying()` 与 `getActiveType()` 方法），方便其他模组实时感知过场动画渲染状态。
- 修复名人堂展示宝可梦叫声未播出的问题：补齐临时实体外观同步、Poser 委托初始化与玩家坐标对齐（避免 Bedrock 声音关键帧在世界原点衰减），并在缺失声音关键帧时自动回退播放物种叫声。
- 修复名人堂第二幕背景重影因实体 Cutout 渲染层忽略透明通道而淡化不足的问题，改为着色器圣殿幕纱二次混合实现柔和透明重影；取消模型局部裁剪框并加入分层深度隔离与宽高净空缩放，避免超大模型或翅膀尾巴被裁切。
- `./gradlew build --no-daemon`、`git diff --check` 与 OpenGL Core Profile 全 8 场景着色器编译及离屏渲染验证通过。

### 1.4.0

- 修复实战 Mega 进化过场中本地训练师消失的问题。战斗运镜仅在场地里的本地玩家挡住镜头中的宝可梦时，隐藏玩家和原版脚下阴影，不再拦截过场界面的玩家模型。
- Mega 等机制过场保留真实玩家渲染器及其装备和伙伴渲染层，可绘制 Mega 手环和肩上的宝可梦。伸手姿势在绘制模型及其渲染层前锁定，过场绘制后恢复。
- 隐藏机制过场特写中的宝可梦头顶名字和等级，保留场地标签和战斗 HUD。
- 为机制过场模型划出单独的 GUI 深度范围，只压缩深度，不缩小画面中的模型；取消屏幕中间一半的裁剪，避免翅膀等宽大部位被截掉。

- 在 Minecraft 1.21.1 NeoForge 上支持 Cobblemon 1.7.3 和 1.8.x，开发依赖更新至 1.8.4；Mega Showdown 联调依赖同步更新。
- 取消待机镜头持续绕圈，改为稳定的双宝可梦构图和小幅漂移；攻击者与目标镜头缓入到更近的角度，并轻微推近。
- 镜头优先寻找更清晰的邻近机位，空间不足时收近，脱离障碍后延迟并平滑拉远。双方构图中心落在墙里时，优先向其中一方寻找墙外的取景点。
- 移除大范围光锥。现在同时采样宝可梦中心和轮廓，并沿视线逐层检测遮挡，可识别双层墙和只挡住模型一部分的门柱；仅擦到一条边缘采样线不会触发淡化。
- 使用 Minecraft 的方块形状判断遮挡，并保留脚下地面的保护范围。每条视线最多记录 4 个遮挡命中，每个客户端 tick 合计最多选取 16 个淡化目标。持续遮挡才逐步淡出；短暂露出时会保留片刻，再逐步恢复，减少闪烁。
- 每个区块分段在同一次网格编译中使用同一份淡化快照。已淡化的方块不再被区块可见性计算当作实心遮挡；方块模型仍按原来的模型层取几何，只把淡化后的顶点写入半透明缓冲。
- `battleOcclusion.enabled` 关闭后仍保留相机避障和机位选择；旧光锥参数不再使用。
- 离线构建和差异检查通过。新增 16 个可复跑的相机几何模拟用例，包括开阔地、双层墙、厚墙扫描上限、贴墙、低天花板、地板保护、门洞、边角擦过、障碍移除、构图中心埋进墙内、门柱遮挡轮廓、半砖，以及玩家位于宝可梦前方、侧边、后方和目标位于镜头背面的情况。运行 `./gradlew checkBattleSightlines --offline` 可单独复跑；游戏内半透明渲染和镜头手感仍待目视验证。

### 1.3.1

- 战斗镜头完全不再对墙壁做出反应：保持原有距离与角度，镜头可以进入或越过墙体，而不是被墙推开。
- 遮挡方块在约半秒内平滑淡出到全透明，而不是瞬间消失：开始挡住构图的方块由原版区块构建器写入半透明渲染层，alpha 从不透明平滑降到全透明，不再遮挡时再平滑恢复；对未淡出的邻居报告为空气，让原本被剔除的相邻面重新生成；完全透明后从网格中彻底移除，避免写入深度遮挡后面的绘制。淡入淡出直接烘焙进区块网格，不依赖额外渲染批次，因此不会出现"没有绘制"的情况。
- 移除按净空与视线评估偏航/俯仰机位的避墙逻辑——正是它让镜头绕开墙而不是穿过去。
- 相机与对战之间挡视线的方块改为按"手电筒光锥"的形状淡出：从相机张开、到目标处截止的圆锥，边缘平滑衰减，所以开口没有生硬的边界。光锥核心完全透明，目标之后的一切完全正常渲染，目标脚下的地面永不处理。每只宝可梦、每位训练师各投一束光锥，因此即使一只在屋内、相机在屋外另一只身后，屋内那只也会被清出视野。
- 淡出的方块彼此之间仍然互相剔除，墙面只呈现为一层表面而不是一堆未受光的内面；同时对未淡出的邻居报告为空气，让原本被剔除的面重新生成——这正是开口能透视的原因。
- 新增 `battleOcclusion` 配置分组。光锥默认开启且可关闭，锥角、边缘柔和度、深度渐变与地面余量均可配置。关闭后回退到原先的机位选择：把镜头换到一个不被墙遮挡的角度，而不是把镜头拉近。
- `./gradlew build` 通过；墙角、低天花板等场景以及镜头贴墙移动时的区块重建开销仍需游戏内目视验证。

### 1.3.0

- 新增分阶段的 Mega Showdown 特效演出，包含训练师胜利姿态与延迟宝可梦显现。
- 四种特殊机制测试命令新增可选物种 ID，可预览指定的仅客户端宝可梦（默认仍为皮卡丘）。
- 更新特殊机制演出流程，在特效期间推进 Cobblemon poser 动画，并按战斗演出流程处理宝可梦显现与吼叫。
- `./gradlew build` 与 `git diff --check` 通过。

### 1.2.0

- 新增野生宝可梦战斗开场，渲染实际对方模型与名称；由物种黑白名单直接控制，默认白名单为神兽与幻兽。
- 新增基于 `NPCEntity.resourceIdentifier` 的训练师 NPC 黑白名单，NPC 默认全部允许，黑名单优先。
- 新增训练师开场、徽章、超级进化、极巨化、Z力量、太晶化及连续播放的完整客户端测试命令；使用模拟参数，不要求战斗 GUI 或安装 Mega Showdown。
- 使用 Minecraft 与 Cobblemon 现有声音事件，为训练师开场和四种特殊机制加入分阶段音效。
- 将客户端配置整理为 `general`、`battleIntro`、`battleCamera`、`megaShowdown` 和 `badges` 五个 TOML 分组；升级后旧版扁平配置会被分组默认值替换，需要重新应用自定义设置。
- 移除独立的 `wildBattleIntros`，改由 `battleIntro.wildPokemonWhitelist` 与 `battleIntro.wildPokemonBlacklist` 完全控制野生开场。
- 战斗镜头根据全部 active Pokémon 的碰撞箱、当前 FOV、屏幕比例和实际焦点自动构图，并评估多个偏航、俯仰机位的净空与主体可见性。
- 保留 Minecraft 原生碰撞射线作为最终保护；撞墙立即收近，离墙平滑拉远。
- 开场模型按实体宽高与分配区域动态缩放，避免大型宝可梦在单打或双打画面中显示不完整。
- 将徽章获得音频从约 -29.7 LUFS 归一化至 -14.0 LUFS，并保留峰值余量。
- 模组元数据继续使用 NeoForge 可解析的语义版本，仅在 JAR 文件名中加入 `neoforge1.21.1` 平台标识，修复 `runClient` 因非法版本号而拒绝启动的问题。
- 在运镜关闭时继续显示动态按键提示，方便玩家发现如何重新启用运镜。
- 修复开场音效被延迟逻辑误拦截、Z 招式提示音不明显，以及野生战斗错误进入训练师开场的问题。
- 宝可梦倒下后，只要同 UUID 模型仍在渲染列表中就继续跟踪；一方消失时不会匹配附近或同名实体，避免战斗结束阶段镜头乱飞。
- `./gradlew build` 与 `git diff --check` 通过，并验证了无全部可选联动模组时的客户端初始化及分组配置自动修正。

### 1.1.4

- 将战斗运镜开关键限制在 Cobblemon 战斗界面，避免在聊天或其他非战斗窗口输入时误触发。
- `./gradlew build` 构建通过。

### 1.1.3

- 将一次性徽章演出进度按单人存档或多人服务器及玩家分别保存，避免旧存档的徽章状态阻止新存档播放特效。
- `./gradlew build` 构建通过。

### 1.1.2

- 修复获得徽章音效实际以四分之一音量播放的问题，现在显式传入音量参数。
- `./gradlew build` 构建通过。

### 1.1.1

- 新增 `pauseDuringCinematics` 配置，可控制支持暂停的过场界面是否暂停游戏世界。
- 修复战斗 Screen 获得焦点时按键无法稳定切换战斗运镜的问题。
- 修复多人双打中同一 NPC 或玩家被重复渲染为两名训练师的问题。
- `./gradlew build` 构建通过。

### 1.1.0

- 在初始 1.0.0 版本基础上扩展战斗演出与模组兼容功能。
- 新增训练师战斗开场、双打训练家分栏开场、NPC 持球动画和动态名称显示。
- 新增平滑战斗运镜、相机碰撞、第三人称切换与原视角恢复。
- 新增读取实际按键绑定的运镜提示。
- 徽章匹配支持精确物品 ID、正则表达式和物品 Tag，Badge Box 与 Cobblemon Pokemon Badges 均为可选联动。
- 新增使用真实徽章物品模型的程序化获得徽章演出。
- 新增 Mega Showdown 可选联动，支持 Mega Evolution、Dynamax、Z-Moves 和 Terastalization 四类演出。
- 修复宝可梦倒下后的镜头乱飞、镜头插值、文字末帧闪烁及双打动画错位问题。
- `./gradlew clean build` 构建通过，并验证了有无可选联动模组两种客户端启动环境。
