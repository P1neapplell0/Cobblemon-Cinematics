package com.p1nero.cceib.api

import com.p1nero.cceib.client.ClientCinematicStateBridge
import net.neoforged.fml.loading.FMLEnvironment

/**
 * 供其他模组查询 Cobblemon Cinematics 当前是否正在绘制全屏过场动画的公开状态接口。
 *
 * Public client-side state bridge allowing external mods (HUD overlays, minimaps, quest trackers,
 * shader/camera mods, etc.) to detect when Cobblemon Cinematics is actively rendering a cinematic.
 *
 * ### Java 调用示例 / Java Usage
 * ```java
 * // 方式 1：直接读取静态布尔字段（零开销，会在每帧/每 tick 及过场启停时自动同步）
 * if (CinematicState.isPlayingCinematic) {
 *     return; // 过场动画播放期间隐藏自定义 HUD
 * }
 *
 * // 方式 2：调用静态方法实时查询（推荐，保证绝对实时）
 * if (CinematicState.isPlaying()) {
 *     return;
 * }
 *
 * // 方式 3：按需区分当前正在播放的具体过场类型
 * if (CinematicState.getActiveType() == CinematicState.ActiveType.HALL_OF_FAME) {
 *     ...
 * }
 * ```
 *
 * ### Kotlin 调用示例 / Kotlin Usage
 * ```kotlin
 * if (CinematicState.isPlaying()) return
 * ```
 *
 * 注：本状态仅在客户端有意义；在独立服务端（Dedicated Server）调用始终安全返回 `false` / [ActiveType.NONE]。
 */
object CinematicState {
    /**
     * 当前正在播放的过场动画类型。
     * Identifies which cinematic is currently active on the client.
     */
    enum class ActiveType {
        /** 当前未播放任何过场动画 / No cinematic is playing. */
        NONE,
        /** 训练师对战开场 / Trainer VS battle intro. */
        BATTLE_INTRO,
        /** 野生/传说宝可梦遭遇开场 / Wild or legendary encounter intro. */
        WILD_ENCOUNTER,
        /** 获得道馆徽章演出 / Gym badge obtained cinematic. */
        BADGE,
        /** 超级进化演出 / Mega Evolution cinematic. */
        MEGA_EVOLUTION,
        /** 极巨化 / 超极巨化演出 / Dynamax or Gigantamax cinematic. */
        DYNAMAX,
        /** Z 招式演出 / Z-Power cinematic. */
        Z_MOVE,
        /** 太晶化演出 / Terastallization cinematic. */
        TERASTALIZATION,
        /** 登入名人堂演出 / Hall of Fame induction cinematic. */
        HALL_OF_FAME,
    }

    /**
     * 静态布尔状态：当且仅当本模组当前正在客户端绘制任意过场动画时为 `true`。
     *
     * Public static volatile flag (`boolean` in Java). `true` while any Cobblemon Cinematics
     * sequence (battle intro, wild encounter, badge, Mega/Dynamax/Z-Move/Tera, or Hall of Fame)
     * is currently active and being rendered on screen.
     */
    @JvmField
    @Volatile
    var isPlayingCinematic: Boolean = false

    /**
     * 静态状态：当前正在绘制的过场动画类型，未播放时为 [ActiveType.NONE]。
     *
     * Public static volatile field reporting the currently active [ActiveType].
     */
    @JvmField
    @Volatile
    var activeType: ActiveType = ActiveType.NONE

    /**
     * 实时查询本模组当前是否正在客户端绘制过场动画，并同步更新 [isPlayingCinematic] 与 [activeType]。
     *
     * Live static query returning `true` when any cinematic is currently active on the client.
     * Safe to call from common code; always returns `false` on a dedicated server.
     */
    @JvmStatic
    fun isPlaying(): Boolean = refresh() != ActiveType.NONE

    /**
     * 实时查询当前正在绘制的具体过场动画类型，未播放时返回 [ActiveType.NONE]。
     *
     * Live static query returning the active [ActiveType], or [ActiveType.NONE] when idle
     * (or on a dedicated server).
     */
    @JvmStatic
    fun getActiveType(): ActiveType = refresh()

    /**
     * 内部同步方法：由本模组在过场启动、渲染、结束及客户端每 tick 调用，保持静态字段与实际状态严格一致。
     *
     * Internal synchronization hook called on cinematic start/render/end and every client tick.
     */
    @JvmStatic
    fun refresh(): ActiveType {
        if (!FMLEnvironment.dist.isClient) {
            isPlayingCinematic = false
            activeType = ActiveType.NONE
            return ActiveType.NONE
        }
        val current = ClientCinematicStateBridge.resolveActiveType()
        activeType = current
        isPlayingCinematic = current != ActiveType.NONE
        return current
    }
}
