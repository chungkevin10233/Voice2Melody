package tw.edu.pu.csim.CHUNG.voice2melody.ui.components

import tw.edu.pu.csim.CHUNG.voice2melody.R
import tw.edu.pu.csim.CHUNG.voice2melody.model.AccompanimentStyle
import tw.edu.pu.csim.CHUNG.voice2melody.model.Mood

// 插圖來源：Microsoft Fluent Emoji（MIT 授權）

val AccompanimentStyle.picture: Int
    get() = when (this) {
        AccompanimentStyle.PIANO -> R.drawable.img_piano
        AccompanimentStyle.GUITAR -> R.drawable.img_guitar
        AccompanimentStyle.CHEERFUL -> R.drawable.img_notes
    }

val Mood.picture: Int
    get() = when (this) {
        Mood.HAPPY -> R.drawable.mood_happy
        Mood.LOVE -> R.drawable.mood_love
        Mood.COOL -> R.drawable.mood_cool
        Mood.SAD -> R.drawable.mood_sad
        Mood.PARTY -> R.drawable.mood_party
    }
