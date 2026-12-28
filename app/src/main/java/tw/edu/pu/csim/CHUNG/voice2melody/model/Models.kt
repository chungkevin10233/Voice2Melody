package tw.edu.pu.csim.CHUNG.voice2melody.model

/** 三種伴奏模板。 */
enum class AccompanimentStyle(val label: String) {
    PIANO("鋼琴"),
    GUITAR("吉他"),
    CHEERFUL("輕快"),
    ;

    companion object {
        fun fromName(name: String): AccompanimentStyle = entries.find { it.name == name } ?: PIANO
    }
}

/** 歌曲心情；資料庫存名稱，label 給畫面與 TalkBack 使用。 */
enum class Mood(val label: String) {
    HAPPY("開心"),
    LOVE("喜歡"),
    COOL("很酷"),
    SAD("難過"),
    PARTY("慶祝"),
    ;

    companion object {
        fun fromName(name: String): Mood = entries.find { it.name == name } ?: HAPPY
    }
}

