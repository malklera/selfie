package ar.mimbi.selfie.util

import android.os.Build
import androidx.annotation.VisibleForTesting
import androidx.exifinterface.media.ExifInterface
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Pure helper for copying EXIF tags from a source [ExifInterface] to a target [ExifInterface]
 * and applying standard metadata attributes to saved pictures.
 */
object ExifTagCopier {

    val TAGS_TO_COPY: Array<String> = arrayOf(
        ExifInterface.TAG_DATETIME,
        ExifInterface.TAG_DATETIME_ORIGINAL,
        ExifInterface.TAG_DATETIME_DIGITIZED,
        ExifInterface.TAG_MAKE,
        ExifInterface.TAG_MODEL,
        ExifInterface.TAG_FLASH,
        ExifInterface.TAG_FOCAL_LENGTH,
        ExifInterface.TAG_WHITE_BALANCE,
        ExifInterface.TAG_EXPOSURE_TIME,
        ExifInterface.TAG_F_NUMBER,
        ExifInterface.TAG_ISO_SPEED_RATINGS,
        ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY,
        ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
        ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
        ExifInterface.TAG_GPS_LATITUDE,
        ExifInterface.TAG_GPS_LATITUDE_REF,
        ExifInterface.TAG_GPS_LONGITUDE,
        ExifInterface.TAG_GPS_LONGITUDE_REF,
        ExifInterface.TAG_GPS_ALTITUDE,
        ExifInterface.TAG_GPS_ALTITUDE_REF,
        ExifInterface.TAG_GPS_DATESTAMP,
        ExifInterface.TAG_GPS_TIMESTAMP
    )

    fun copyExifTags(source: ExifInterface, target: ExifInterface) {
        for (tag in TAGS_TO_COPY) {
            val value = source.getAttribute(tag)
            if (!value.isNullOrEmpty()) {
                target.setAttribute(tag, value)
            }
        }
    }

    @VisibleForTesting
    internal fun formatExifDateTime(
        timestampMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val formatter = DateTimeFormatter.ofPattern("yyyy:MM:dd HH:mm:ss", Locale.US)
            val instant = Instant.ofEpochMilli(timestampMillis)
            val zdt = instant.atZone(timeZone.toZoneId())
            zdt.format(formatter)
        } else {
            val sdf = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US)
            sdf.timeZone = timeZone
            sdf.format(Date(timestampMillis))
        }
    }

    @VisibleForTesting
    internal fun formatExifOffset(
        timestampMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val formatter = DateTimeFormatter.ofPattern("XXX", Locale.US)
            val instant = Instant.ofEpochMilli(timestampMillis)
            val zdt = instant.atZone(timeZone.toZoneId())
            zdt.format(formatter)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            val sdf = SimpleDateFormat("XXX", Locale.US)
            sdf.timeZone = timeZone
            sdf.format(Date(timestampMillis))
        } else {
            val sdf = SimpleDateFormat("Z", Locale.US)
            sdf.timeZone = timeZone
            val raw = sdf.format(Date(timestampMillis))
            if (raw.length == 5) {
                "${raw.substring(0, 3)}:${raw.substring(3)}"
            } else {
                raw
            }
        }
    }

    fun applyExifAttributes(
        exif: ExifInterface,
        bitmapWidth: Int,
        bitmapHeight: Int,
        originalExif: ExifInterface? = null,
        timestampMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault(),
        manufacturer: String = Build.MANUFACTURER,
        model: String = Build.MODEL,
        software: String = AppVersion.getSoftwareMetadata()
    ) {
        if (originalExif != null) {
            copyExifTags(originalExif, exif)
        }

        exif.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
        exif.setAttribute(ExifInterface.TAG_IMAGE_WIDTH, bitmapWidth.toString())
        exif.setAttribute(ExifInterface.TAG_IMAGE_LENGTH, bitmapHeight.toString())

        exif.setAttribute(ExifInterface.TAG_SOFTWARE, software)

        if (exif.getAttribute(ExifInterface.TAG_MAKE).isNullOrEmpty()) {
            exif.setAttribute(ExifInterface.TAG_MAKE, manufacturer)
        }
        if (exif.getAttribute(ExifInterface.TAG_MODEL).isNullOrEmpty()) {
            exif.setAttribute(ExifInterface.TAG_MODEL, model)
        }

        val nowFormatted = formatExifDateTime(timestampMillis, timeZone)
        val offsetFormatted = formatExifOffset(timestampMillis, timeZone)

        if (exif.getAttribute(ExifInterface.TAG_DATETIME).isNullOrEmpty()) {
            exif.setAttribute(ExifInterface.TAG_DATETIME, nowFormatted)
        }
        if (exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL).isNullOrEmpty()) {
            exif.setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, nowFormatted)
        }
        if (exif.getAttribute(ExifInterface.TAG_DATETIME_DIGITIZED).isNullOrEmpty()) {
            exif.setAttribute(ExifInterface.TAG_DATETIME_DIGITIZED, nowFormatted)
        }
        if (exif.getAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL).isNullOrEmpty()) {
            exif.setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, offsetFormatted)
        }
    }
}
