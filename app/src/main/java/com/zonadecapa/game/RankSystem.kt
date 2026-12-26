package com.zonadecapa.game

import androidx.compose.ui.graphics.Color

enum class RankTier(
    val displayName: String,
    val shortName: String,
    val minPoints: Int,
    val maxPointsExclusive: Int,
    val primaryColor: Color,
    val secondaryColor: Color,
    val iconGlyph: String
) {
    TERRA(
        displayName = "Terra",
        shortName = "TER",
        minPoints = 0,
        maxPointsExclusive = 300,
        primaryColor = Color(0xFF9E6B43),
        secondaryColor = Color(0xFF5D3A21),
        iconGlyph = "I"
    ),
    PLASTICO(
        displayName = "Plástico",
        shortName = "PLA",
        minPoints = 300,
        maxPointsExclusive = 600,
        primaryColor = Color(0xFFC5CFD6),
        secondaryColor = Color(0xFF7D8B96),
        iconGlyph = "II"
    ),
    FERRO(
        displayName = "Ferro",
        shortName = "FER",
        minPoints = 600,
        maxPointsExclusive = 1000,
        primaryColor = Color(0xFF8C97A4),
        secondaryColor = Color(0xFF4C5662),
        iconGlyph = "III"
    ),
    BRONZE(
        displayName = "Bronze",
        shortName = "BRO",
        minPoints = 1000,
        maxPointsExclusive = 1400,
        primaryColor = Color(0xFFCD7F32),
        secondaryColor = Color(0xFF7C4415),
        iconGlyph = "B"
    ),
    PRATA(
        displayName = "Prata",
        shortName = "PRA",
        minPoints = 1400,
        maxPointsExclusive = 1900,
        primaryColor = Color(0xFFE1E8EE),
        secondaryColor = Color(0xFF8A99A8),
        iconGlyph = "P"
    ),
    OURO(
        displayName = "Ouro",
        shortName = "OUR",
        minPoints = 1900,
        maxPointsExclusive = 2400,
        primaryColor = Color(0xFFFFC107),
        secondaryColor = Color(0xFFB26A00),
        iconGlyph = "O"
    ),
    PLATINA(
        displayName = "Platina",
        shortName = "PLT",
        minPoints = 2400,
        maxPointsExclusive = 3000,
        primaryColor = Color(0xFF39E6C4),
        secondaryColor = Color(0xFF0E7C6B),
        iconGlyph = "PL"
    ),
    DIAMANTE(
        displayName = "Diamante",
        shortName = "DIA",
        minPoints = 3000,
        maxPointsExclusive = 3600,
        primaryColor = Color(0xFF47B8FF),
        secondaryColor = Color(0xFF1557B0),
        iconGlyph = "D"
    ),
    MESTRE(
        displayName = "Mestre",
        shortName = "MST",
        minPoints = 3600,
        maxPointsExclusive = 4200,
        primaryColor = Color(0xFFFF3B4E),
        secondaryColor = Color(0xFF8E0F21),
        iconGlyph = "M"
    ),
    MESTRE_DOS_MESTRES(
        displayName = "Mestre dos Mestres",
        shortName = "MDM",
        minPoints = 4200,
        maxPointsExclusive = 4800,
        primaryColor = Color(0xFFB85CFF),
        secondaryColor = Color(0xFF5A1696),
        iconGlyph = "MM"
    ),
    MESTRE_LENDARIO(
        displayName = "Mestre Lendário",
        shortName = "MLD",
        minPoints = 4800,
        maxPointsExclusive = 5400,
        primaryColor = Color(0xFFFF8811),
        secondaryColor = Color(0xFF9E1C00),
        iconGlyph = "ML"
    ),
    MESTRE_DIVINO(
        displayName = "Mestre Divino",
        shortName = "MDV",
        minPoints = 5400,
        maxPointsExclusive = 6000,
        primaryColor = Color(0xFFE0FFFF),
        secondaryColor = Color(0xFF00B4D8),
        iconGlyph = "MD"
    ),
    DEMONIO_DA_GUERRA(
        displayName = "Demônio da Guerra",
        shortName = "DDG",
        minPoints = 6000,
        maxPointsExclusive = Int.MAX_VALUE,
        primaryColor = Color(0xFFFF1E38),
        secondaryColor = Color(0xFF280207),
        iconGlyph = "DW"
    );

    companion object {
        fun fromPoints(points: Int): RankTier {
            val safe = points.coerceAtLeast(0)
            return entries.lastOrNull { safe >= it.minPoints } ?: TERRA
        }

        fun progressFraction(points: Int): Float {
            val tier = fromPoints(points)
            if (tier == DEMONIO_DA_GUERRA) return 1f
            val span = (tier.maxPointsExclusive - tier.minPoints).coerceAtLeast(1)
            return ((points - tier.minPoints).toFloat() / span.toFloat()).coerceIn(0f, 1f)
        }

        fun nextTier(tier: RankTier): RankTier? {
            val idx = tier.ordinal + 1
            return if (idx in entries.indices) entries[idx] else null
        }

        /**
         * Calculates BR Ranked points delta based on placement out of [totalPlayers],
         * eliminations, headshots, and current tier entry cost.
         */
        fun computeBrPointsDelta(
            currentPoints: Int,
            rank: Int,
            totalPlayers: Int,
            kills: Int,
            headshots: Int
        ): Int {
            val tier = fromPoints(currentPoints)
            val entryCost = when {
                tier.ordinal <= 2 -> 0     // Terra, Plástico, Ferro
                tier.ordinal <= 5 -> 8     // Bronze, Prata, Ouro
                tier.ordinal <= 7 -> 18    // Platina, Diamante
                tier.ordinal <= 10 -> 28   // Mestre .. Lendário
                else -> 36                 // Divino, Demônio da Guerra
            }
            val placementFrac = 1f - ((rank - 1).toFloat() / (totalPlayers - 1).coerceAtLeast(1).toFloat())
            val placementBonus = when {
                rank == 1 -> 58
                rank <= 3 -> 42
                rank <= 10 -> 26
                else -> (placementFrac * 22f).toInt()
            }
            val combatBonus = (kills * 6).coerceAtMost(48) + (headshots * 2).coerceAtMost(16)
            return (placementBonus + combatBonus - entryCost).coerceIn(-35, 95)
        }

        /**
         * Calculates Clash Squad 4v4 Ranked points delta.
         */
        fun computeCsPointsDelta(
            currentPoints: Int,
            wonSeries: Boolean,
            roundsWon: Int,
            roundsLost: Int,
            kills: Int,
            headshots: Int
        ): Int {
            val tier = fromPoints(currentPoints)
            val base = if (wonSeries) {
                34 + ((roundsWon - roundsLost).coerceAtLeast(1) * 4) + (kills * 2).coerceAtMost(18) + (headshots).coerceAtMost(8)
            } else {
                val penalty = when {
                    tier.ordinal <= 2 -> 6
                    tier.ordinal <= 5 -> 14
                    tier.ordinal <= 8 -> 22
                    else -> 28
                }
                val consolation = (roundsWon * 3) + (kills).coerceAtMost(8)
                consolation - penalty
            }
            return base.coerceIn(-32, 72)
        }
    }
}
