package com.korazol.app

internal data class NativeOpenPortrait(
    val asset:String,
    val playerId:String,
    val sourceFile:String,
    val taken:String,
    val license:String="CC0 1.0",
    val author:String="Timmy96"
) {
    val uri get()="file:///android_asset/open-portraits/$asset.webp"
    val source get()="https://commons.wikimedia.org/wiki/File:$sourceFile"
    val licenseUrl get()=if(license=="CC0 1.0") "https://creativecommons.org/publicdomain/zero/1.0/" else "https://creativecommons.org/licenses/by-sa/4.0/"
}

private data class Entry(val name:String,val shirt:String,val photo:NativeOpenPortrait)
private val brentfordPortraits=listOf(
    Entry("Igor Thiago","9",NativeOpenPortrait("igor","301894","Igor_Thiago_05092026_%281%29.jpg","2026-09-05")),
    Entry("Dango Ouattara","11",NativeOpenPortrait("dango","315530","Dango_Ouattara_05092026_%281%29.jpg","2026-09-05")),
    Entry("Mikkel Damsgaard","24",NativeOpenPortrait("mikkel","308932","Mikkel_Damsgaard.jpg","2026-09-05","CC BY-SA 4.0")),
    Entry("Jaidon Anthony","19",NativeOpenPortrait("jaidon","307657","Jaidon_Anthony_05092026_%281%29.jpg","2026-09-05")),
    Entry("Keane Lewis-Potter","23",NativeOpenPortrait("keane","284490","Keane_Lewis-Potter_05092026_%281%29.jpg","2026-09-05")),
    Entry("Mamadou Sangare","18",NativeOpenPortrait("mamadou","228547","Mamadou_Sangare_05092026_%281%29.jpg","2026-09-05")),
    Entry("Sepp van den Berg","4",NativeOpenPortrait("sepp","270507","Sepp_van_den_Berg_29112025_%282%29.jpg","2025-11-29")),
    Entry("Kristoffer Ajer","20",NativeOpenPortrait("ajer","206173","Kristoffer_Ajer_05092026_%281%29.jpg","2026-09-05")),
    Entry("Michael Kayode","33",NativeOpenPortrait("kayode","356640","Michael_Kayode_05092026_%281%29.jpg","2026-09-05")),
    Entry("Caoimhín Kelleher","1",NativeOpenPortrait("kelleher","275599","Caoimh%C3%ADn_Kelleher_05092026_%281%29.jpg","2026-09-05")),
    Entry("Vitaly Janelt","27",NativeOpenPortrait("janelt","225564","Vitaly_Janelt_05092026_%285%29.jpg","2026-09-05"))
)

private val newcastlePortraits=listOf(
    Entry("Lukás Hornícek","21",NativeOpenPortrait("hornicek","319267","Luk%C3%A1%C5%A1_Horn%C3%AD%C4%8Dek_07112026_%281%29.jpg","2026-11-07")),
    Entry("Dan Burn","33",NativeOpenPortrait("burn","198138","Dan_Burn_07112026_%281%29.jpg","2026-11-07")),
    Entry("Malick Thiaw","12",NativeOpenPortrait("thiaw","303444","Malick_Thiaw_07112026_%281%29.jpg","2026-11-07")),
    Entry("Lewis Hall","3",NativeOpenPortrait("hall","106139","Lewis_Hall_07112026_%281%29.jpg","2026-11-07")),
    Entry("Lewis Miley","67",NativeOpenPortrait("miley","349078","Lewis_Miley_07112026_%281%29.jpg","2026-11-07")),
    Entry("Jacob Ramsey","41",NativeOpenPortrait("ramsey","286090","Jacob_Ramsey_24052026_%282%29.jpg","2026-05-24")),
    Entry("Nico González","6",NativeOpenPortrait("nico","323986","Nico_Gonz%C3%A1lez_07112026_%281%29.jpg","2026-11-07")),
    Entry("Matias Fernandez-Pardo","20",NativeOpenPortrait("pardo","359651","Matias_Fernandez-Pardo_Belgium_v_USA_6_July_2026-248.jpg","2026-07-06","CC BY-SA 4.0","Bryan Berlin")),
    Entry("Harvey Barnes","11",NativeOpenPortrait("barnes","243386","Harvey_Barnes_07112026_%281%29.jpg","2026-11-07")),
    Entry("Jacob Murphy","23",NativeOpenPortrait("murphy","172836","Jacob_Murphy_07112026_%281%29.jpg","2026-11-07")),
)
private val nassrPortraits=listOf(
    Entry("Cristiano Ronaldo","7",NativeOpenPortrait("sa-ronaldo","22774","Cristiano_Ronaldo_Croatia_v_Portugal_2_July_2026-075_%28cropped%29.jpg","2026-07-02","CC BY-SA 4.0","Bryan Berlin")),
    Entry("Joao Felix","79",NativeOpenPortrait("sa-felix","276350","Joao_Felix_Croatia_v_Portugal_2_July_2026-007.jpg","2026-07-02","CC BY-SA 4.0","Bryan Berlin")),
    Entry("Sadio Mané","10",NativeOpenPortrait("sa-mane","169797","Sadio_Mane_France_v_Senegal_16_June_2026-450.jpg","2026-06-16","CC BY-SA 4.0","Bryan Berlin"))
)

private val ahliPortraits=listOf(
    Entry("Edouard Mendy","16",NativeOpenPortrait("sa-mendy","238362","Edouard_Mendy_France_v_Senegal_16_June_2026-375_%28cropped%29.jpg","2026-06-16","CC BY-SA 4.0","Bryan Berlin")),
    Entry("Roger Ibañez","3",NativeOpenPortrait("sa-ibanez","259835","Ibanez_Brazil_V_Morocco_13_June_2026-66.jpg","2026-06-13","CC BY-SA 4.0","Bryan Berlin")),
    Entry("Francisco Trincão","7",NativeOpenPortrait("sa-trincao","274159","Francisco_Trinc%C3%A3o_USMNT_v_Portugal_Mar_31_2026-55_%28cropped%29.jpg","2026-03-31","CC BY-SA 4.0","Bryan Berlin"))
)

internal fun nativeOpenPortrait(player:Player,team:NativeTeamRef):NativeOpenPortrait? {
    val club=playerNameKey(team.name.trim())
    val (expectedClubId, roster)=when(club) {
        "brentford","brentfordfc","برينتفورد","برنتفورد" -> "337" to brentfordPortraits
        "newcastle","newcastleunited","newcastleunitedfc","نيوكاسل","نيوكاسليونايتد" -> "361" to newcastlePortraits
        "alnassr","alnassrfc","النصر","النصرالسعودي" -> "817" to nassrPortraits
        "alahli","alahlisc","alahlisaudi","alahlijeddah","الاهلي","الأهلي","الأهليالسعودي" -> "8346" to ahliPortraits
        else -> return null
    }
    val id=validPlayerId(player.athleteId)
    val clubId=espnNativeCrestId(team.crest)
    if(clubId!=null && clubId!=expectedClubId) return null
    val domesticSaudi=expectedClubId in setOf("817","8346")
    if(domesticSaudi && team.league !in setOf("ksa.1","ksa.super_cup","afc.champions")) return null
    if(id==null && clubId==null && team.league !in (if(domesticSaudi) setOf("ksa.1","ksa.super_cup") else setOf("eng.1"))) return null
    val name=playerNameKey(player.name)
    return roster.singleOrNull { entry ->
        val exactName=name.isNotBlank() && name==playerNameKey(entry.name)
        exactName && (if(id!=null) id==entry.photo.playerId else player.number==entry.shirt)
    }?.photo
}
