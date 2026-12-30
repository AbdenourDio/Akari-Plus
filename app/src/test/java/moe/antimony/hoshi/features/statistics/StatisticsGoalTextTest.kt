package moe.antimony.hoshi.features.statistics

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class StatisticsGoalTextTest {
    private fun today(characters: Int = 0, seconds: Double = 0.0) = TodayStatisticsUi(
        date = LocalDate.of(2026, 12, 30), totalCharacters = characters, readingSeconds = seconds, targetPercent = 0, averageSpeedPerHour = 0, dailyStreakDays = 0,
    )

    @Test
    fun remainingMinutesRoundUpUntilTheGoalIsMet() {
        val goal = StatisticsTargetSettings(dailyTargetType = DailyTargetType.Duration, dailyDurationTargetMinutes = 30)
        assertEquals(30, statisticsLeftToGoal(today(), goal))
        assertEquals(1, statisticsLeftToGoal(today(seconds = 29 * 60 + 59.0), goal))
        assertEquals(0, statisticsLeftToGoal(today(seconds = 31 * 60.0), goal))
    }

    @Test
    fun remainingCharactersNeverGoNegative() {
        val goal = StatisticsTargetSettings(dailyTargetType = DailyTargetType.Characters, dailyCharacterTarget = 5_000)
        assertEquals(3_800, statisticsLeftToGoal(today(characters = 1_200), goal))
        assertEquals(0, statisticsLeftToGoal(today(characters = 9_000), goal))
    }
}
