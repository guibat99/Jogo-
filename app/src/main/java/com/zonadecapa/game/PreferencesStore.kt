package com.zonadecapa.game

import android.content.Context

class PreferencesStore(context: Context) {
    private val prefs = context.getSharedPreferences("zona_de_capa_prefs", Context.MODE_PRIVATE)

    fun loadSettings(): PlayerSettings {
        val skinName = prefs.getString(KEY_SKIN, CharacterSkin.SOLDIER.name)
        val skin = CharacterSkin.entries.firstOrNull { it.name == skinName } ?: CharacterSkin.SOLDIER
        return PlayerSettings(
            sensitivityGeneral = prefs.getFloat(KEY_SENS_GENERAL, 0.55f),
            sensitivityAds = prefs.getFloat(KEY_SENS_ADS, 0.42f),
            sensitivityCapa = prefs.getFloat(KEY_SENS_CAPA, 0.68f),
            audioVolume = prefs.getFloat(KEY_VOLUME, 0.85f),
            invertPitch = prefs.getBoolean(KEY_INVERT_PITCH, false),
            vibrationEnabled = prefs.getBoolean(KEY_VIBRATION, true),
            aimAssistEnabled = prefs.getBoolean(KEY_AIM_ASSIST, true),
            selectedSkin = skin
        )
    }

    fun saveSettings(settings: PlayerSettings) {
        prefs.edit()
            .putFloat(KEY_SENS_GENERAL, settings.sensitivityGeneral)
            .putFloat(KEY_SENS_ADS, settings.sensitivityAds)
            .putFloat(KEY_SENS_CAPA, settings.sensitivityCapa)
            .putFloat(KEY_VOLUME, settings.audioVolume)
            .putBoolean(KEY_INVERT_PITCH, settings.invertPitch)
            .putBoolean(KEY_VIBRATION, settings.vibrationEnabled)
            .putBoolean(KEY_AIM_ASSIST, settings.aimAssistEnabled)
            .putString(KEY_SKIN, settings.selectedSkin.name)
            .apply()
    }

    fun loadProfile(): PlayerProfile {
        val unlockedRaw = prefs.getString(KEY_UNLOCKED_SKINS, "classic") ?: "classic"
        val unlocked = unlockedRaw.split(",").filter { it.isNotBlank() }.toSet().ifEmpty { setOf("classic") }
        val equipped = prefs.getString(KEY_EQUIPPED_SKIN, "classic") ?: "classic"
        val savedNick = prefs.getString(KEY_NICKNAME, null)
        val nickname = if (savedNick.isNullOrBlank()) {
            val gen = "Capa${(100..999).random()}"
            prefs.edit().putString(KEY_NICKNAME, gen).apply()
            gen
        } else savedNick
        return PlayerProfile(
            nickname = nickname,
            level = prefs.getInt(KEY_LEVEL, 1).coerceAtLeast(1),
            xp = prefs.getInt(KEY_XP, 0).coerceAtLeast(0),
            gold = prefs.getInt(KEY_GOLD, 180).coerceAtLeast(0),
            unlockedSkinIds = unlocked,
            equippedSkinId = if (equipped in unlocked) equipped else "classic",
            totalBooyahs = prefs.getInt(KEY_BOOYAHS, 0),
            bestKills = prefs.getInt(KEY_BEST_KILLS, 0),
            bestCapaStreak = prefs.getInt(KEY_BEST_STREAK, 0),
            totalMatches = prefs.getInt(KEY_MATCHES, 0),
            brRankPoints = prefs.getInt(KEY_BR_RANK_PTS, 0).coerceAtLeast(0),
            csRankPoints = prefs.getInt(KEY_CS_RANK_PTS, 0).coerceAtLeast(0),
            csWins = prefs.getInt(KEY_CS_WINS, 0).coerceAtLeast(0),
            x1Wins = prefs.getInt(KEY_X1_WINS, 0).coerceAtLeast(0)
        )
    }

    fun saveNickname(raw: String): PlayerProfile {
        val clean = raw.trim().replace(Regex("[^a-zA-Z0-9_áéíóúãõçÁÉÍÓÚÃÕÇ-]"), "").take(16)
        val finalName = if (clean.length >= 2) clean else loadProfile().nickname
        prefs.edit().putString(KEY_NICKNAME, finalName).apply()
        return loadProfile()
    }

    fun saveProfile(p: PlayerProfile) {
        prefs.edit()
            .putString(KEY_NICKNAME, p.nickname)
            .putInt(KEY_LEVEL, p.level)
            .putInt(KEY_XP, p.xp)
            .putInt(KEY_GOLD, p.gold)
            .putString(KEY_UNLOCKED_SKINS, p.unlockedSkinIds.joinToString(","))
            .putString(KEY_EQUIPPED_SKIN, p.equippedSkinId)
            .putInt(KEY_BOOYAHS, p.totalBooyahs)
            .putInt(KEY_BEST_KILLS, p.bestKills)
            .putInt(KEY_BEST_STREAK, p.bestCapaStreak)
            .putInt(KEY_MATCHES, p.totalMatches)
            .putInt(KEY_BR_RANK_PTS, p.brRankPoints.coerceIn(0, 50000))
            .putInt(KEY_CS_RANK_PTS, p.csRankPoints.coerceIn(0, 50000))
            .putInt(KEY_CS_WINS, p.csWins.coerceAtLeast(0))
            .putInt(KEY_X1_WINS, p.x1Wins.coerceAtLeast(0))
            .apply()
    }

    fun addRewards(goldEarned: Int, xpEarned: Int, bestStreakUpdate: Int = 0): Pair<PlayerProfile, Boolean> {
        val cur = loadProfile()
        var lvl = cur.level
        var xp = cur.xp + xpEarned
        var leveledUp = false
        while (xp >= (120 + (lvl - 1) * 80)) {
            xp -= (120 + (lvl - 1) * 80)
            lvl++
            leveledUp = true
        }
        val updated = cur.copy(
            level = lvl,
            xp = xp,
            gold = cur.gold + goldEarned,
            bestCapaStreak = maxOf(cur.bestCapaStreak, bestStreakUpdate)
        )
        saveProfile(updated)
        return Pair(updated, leveledUp)
    }

    fun recordMatchResult(
        isBooyah: Boolean,
        kills: Int,
        goldEarned: Int,
        xpEarned: Int,
        brRankDelta: Int = 0,
        csRankDelta: Int = 0,
        csWin: Boolean = false,
        x1Win: Boolean = false
    ): Pair<PlayerProfile, Boolean> {
        val (rewarded, leveledUp) = addRewards(goldEarned, xpEarned)
        val updated = rewarded.copy(
            totalBooyahs = rewarded.totalBooyahs + if (isBooyah) 1 else 0,
            bestKills = maxOf(rewarded.bestKills, kills),
            totalMatches = rewarded.totalMatches + 1,
            brRankPoints = (rewarded.brRankPoints + brRankDelta).coerceIn(0, 50000),
            csRankPoints = (rewarded.csRankPoints + csRankDelta).coerceIn(0, 50000),
            csWins = rewarded.csWins + if (csWin) 1 else 0,
            x1Wins = rewarded.x1Wins + if (x1Win) 1 else 0
        )
        saveProfile(updated)
        return Pair(updated, leveledUp)
    }

    fun unlockOrEquipSkin(style: SkinStyle): PlayerProfile {
        val cur = loadProfile()
        if (style.id in cur.unlockedSkinIds) {
            val updated = cur.copy(equippedSkinId = style.id)
            saveProfile(updated)
            return updated
        }
        if (cur.gold >= style.priceGold && cur.level >= style.requiredLevel) {
            val updated = cur.copy(
                gold = cur.gold - style.priceGold,
                unlockedSkinIds = cur.unlockedSkinIds + style.id,
                equippedSkinId = style.id
            )
            saveProfile(updated)
            return updated
        }
        return cur
    }

    companion object {
        private const val KEY_SENS_GENERAL = "sens_general"
        private const val KEY_SENS_ADS = "sens_ads"
        private const val KEY_SENS_CAPA = "sens_capa"
        private const val KEY_VOLUME = "audio_volume"
        private const val KEY_INVERT_PITCH = "invert_pitch"
        private const val KEY_VIBRATION = "vibration_enabled"
        private const val KEY_AIM_ASSIST = "aim_assist_enabled"
        private const val KEY_NICKNAME = "player_nickname"
        private const val KEY_SKIN = "selected_skin"
        private const val KEY_LEVEL = "player_level"
        private const val KEY_XP = "player_xp"
        private const val KEY_GOLD = "player_gold"
        private const val KEY_UNLOCKED_SKINS = "unlocked_skins"
        private const val KEY_EQUIPPED_SKIN = "equipped_skin"
        private const val KEY_BOOYAHS = "total_booyahs"
        private const val KEY_BEST_KILLS = "best_kills"
        private const val KEY_BEST_STREAK = "best_streak"
        private const val KEY_MATCHES = "total_matches"
        private const val KEY_BR_RANK_PTS = "br_rank_points"
        private const val KEY_CS_RANK_PTS = "cs_rank_points"
        private const val KEY_CS_WINS = "cs_wins"
        private const val KEY_X1_WINS = "x1_wins"
    }
}
