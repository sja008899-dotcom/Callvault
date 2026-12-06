package com.example.recording

enum class AudioQuality(
    val sampleRateHz: Int,
    val bitRateBps: Int,
    val labelEn: String,
    val labelFa: String
) {
    COMPACT(
        sampleRateHz = 16_000,
        bitRateBps = 64_000,
        labelEn = "16 kHz / 64 kbps (Compact)",
        labelFa = "۱۶ کیلوهرتز / ۶۴ کیلوبیت (کم‌حجم)"
    ),
    STANDARD(
        sampleRateHz = 22_050,
        bitRateBps = 80_000,
        labelEn = "22 kHz / 80 kbps (Balanced)",
        labelFa = "۲۲ کیلوهرتز / ۸۰ کیلوبیت (متعادل)"
    ),
    HIGH(
        sampleRateHz = 24_000,
        bitRateBps = 96_000,
        labelEn = "24 kHz / 96 kbps (Clear)",
        labelFa = "۲۴ کیلوهرتز / ۹۶ کیلوبیت (وضوح بالا)"
    )
}
