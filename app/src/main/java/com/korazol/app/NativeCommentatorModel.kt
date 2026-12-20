package com.korazol.app

internal const val COMMENTATOR_MAX_MS=10_000L
internal const val COMMENTATOR_MIN_MS=900L
internal const val COMMENTATOR_FPS=18
private const val COMMENTATOR_BETA="com.ninetyplusscore.beta"
// One reversible switch; does not affect follows, standings, match timelines, or push.
private const val COMMENTATOR_ENABLED=true

internal fun commentatorAvailable(packageName:String)=COMMENTATOR_ENABLED && packageName==COMMENTATOR_BETA

internal data class CommentatorGoal(
    val home:String,val away:String,val scorer:String,val team:String,val minute:String,
    val score:ScoreSides?,val arabic:Boolean
)

private fun clipLabel(source:String)=source.replace(Regex("[\\p{Cc}\\p{Cf}]")," ").trim().take(90)

internal fun commentatorGoal(match:Match,moment:Moment,language:NativeLanguage):CommentatorGoal? {
    if(moment.type!="هدف") return null
    val minute=formattedArchiveMinute(moment.minute)
    if(minute=="—") return null
    val home=clipLabel(language.team(match.home))
    val away=clipLabel(language.team(match.away))
    if(home.isEmpty() || away.isEmpty() || home==away) return null
    return CommentatorGoal(home,away,clipLabel(language.player(moment.person)),if(moment.home) home else away,
        minute,archiveGoalScore(moment,scoreSides(match.score)),language.rtl)
}

internal fun commentatorFrameCount(durationUs:Long):Int? {
    if(durationUs !in COMMENTATOR_MIN_MS*1000..(COMMENTATOR_MAX_MS+200)*1000)return null
    return ((durationUs*COMMENTATOR_FPS+999_999L)/1_000_000L).toInt()
}
