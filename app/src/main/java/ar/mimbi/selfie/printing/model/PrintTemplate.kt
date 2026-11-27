package ar.mimbi.selfie.printing.model

/**
 * Defines page layout and photo slot positions along with printing configuration.
 * Each template represents ONE future PDF page.
 */
data class PrintTemplate(
    val id: Int,
    val description: String,
    val slots: List<PhotoSlot>,
    val version: Int = 1,
    val quality: String = "Alta (300 DPI)",
    val dpi: Int = 300,
    val colorMode: ColorMode = ColorMode.COLOR,
    val mediaSize: MediaSize = MediaSize.ISO_A4,
    val widthCm: Float = mediaSize.widthCm,
    val heightCm: Float = mediaSize.heightCm,
    val pageType: String = mediaSize.label,
) {
    val slotCount: Int get() = slots.size
}
