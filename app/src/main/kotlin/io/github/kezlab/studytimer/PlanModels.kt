package io.github.kezlab.studytimer

enum class PlanCategory(val label: String) {
    ALL("전체"),
    FOCUS("집중"),
    REVIEW("복습"),
    DONE("완료"),
}

enum class PlanItemType {
    SUMMARY_BANNER,
    PLAN_CARD,
}

data class PlanPreset(
    val id: String,
    val label: String,
    val minutes: Int,
)

data class StudyPlanItem(
    val id: Long,
    val title: String,
    val subject: String,
    val category: PlanCategory,
    val durationMinutes: Int,
    val focusScore: Int,
    val completed: Boolean,
    val memo: String,
    val checklist: List<String>,
    val createdAtMillis: Long,
    val type: PlanItemType = PlanItemType.PLAN_CARD,
)

private val forbiddenGoalRegex = Regex("[!@#\$%^&*]")

fun validatePlanGoal(query: String): String? = when {
    query.isNotEmpty() && query.trim().length < 3 ->
        "목표는 3글자 이상 입력해 주세요. (현재 ${query.trim().length}자)"
    forbiddenGoalRegex.containsMatchIn(query) ->
        "특수문자(!@# 등)는 공부 목표에 사용할 수 없어요."
    query.length > 30 ->
        "공부 목표는 30자 이내로 적어 주세요."
    else -> null
}

object PlanSeedData {
    val presets: List<PlanPreset> = listOf(
        PlanPreset("p15", "15분", 15),
        PlanPreset("p25", "25분", 25),
        PlanPreset("p50", "50분", 50),
        PlanPreset("p10", "10분", 10),
    )

    fun createInitialPlans(): List<StudyPlanItem> {
        val baseTime = 1_767_000_000_000L
        val subjects = listOf(
            "Jetpack Compose" to "리컴포지션 스코프와 Phase 분리 정리",
            "Android Runtime" to "Perfetto 시스템 트레이스 프레임 분석",
            "Kotlin Coroutines" to "StateFlow · SharedFlow 백프레셔 비교",
            "Afsm 상태 머신" to "타이머 복구 전이와 부수효과 검증",
            "운영체제" to "스레드 스케줄링과 컨텍스트 스위칭",
            "네트워크" to "오프라인 재시도와 멱등 세션 업로드",
            "데이터베이스" to "자정 경계 구간 분할과 인덱스 선택도",
            "알고리즘" to "DP 상태 전이 테이블 최적화 풀이",
        )
        val result = ArrayList<StudyPlanItem>(48)
        for (i in 1..48) {
            val (subject, desc) = subjects[(i - 1) % subjects.size]
            val isCompleted = i % 3 == 0
            val cat = when {
                isCompleted -> PlanCategory.DONE
                i % 2 == 0 -> PlanCategory.REVIEW
                else -> PlanCategory.FOCUS
            }
            result += StudyPlanItem(
                id = i.toLong(),
                title = "$subject #$i · $desc",
                subject = subject,
                category = cat,
                durationMinutes = 15 + (i * 5) % 40,
                focusScore = 70 + (i * 9) % 29,
                completed = isCompleted,
                memo = "계획 #$i 메모: 핵심 개념을 정리하고 타이머 집중 구간 안에 실습 검증까지 마칩니다.",
                checklist = listOf(
                    "핵심 개념 3줄 요약",
                    "예제 코드 실행 및 측정",
                    "헷갈린 지점 복습 기록",
                ),
                createdAtMillis = baseTime - i * 3_600_000L,
                type = PlanItemType.PLAN_CARD,
            )
        }
        return result
    }
}
