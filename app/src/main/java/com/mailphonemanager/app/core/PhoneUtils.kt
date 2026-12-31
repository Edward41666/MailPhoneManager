package com.mailphonemanager.app.core

import com.google.i18n.phonenumbers.NumberParseException
import com.google.i18n.phonenumbers.PhoneNumberUtil
import com.google.i18n.phonenumbers.Phonenumber
import java.util.Locale

data class ParsedPhone(
    val e164: String,
    val nationalNumber: String,
    val internationalFormat: String,
    val countryIso: String,
    val countryName: String,
    val callingCode: String
)

object PhoneUtils {
    private val util: PhoneNumberUtil get() = PhoneNumberUtil.getInstance()

    fun parse(raw: String, defaultRegion: String): ParsedPhone? {
        val input = raw.trim()
        if (input.length < 4) return null
        return try {
            val candidate = if (input.startsWith("+")) input
            else util.parse(input, defaultRegion.uppercase(Locale.ROOT)).let { input }
            val region = if (input.startsWith("+")) null else defaultRegion.uppercase(Locale.ROOT)
            val number: Phonenumber.PhoneNumber = util.parse(candidate, region)
            if (!util.isValidNumber(number)) null else toParsed(number, defaultRegion)
        } catch (e: NumberParseException) {
            null
        }
    }

    private fun toParsed(number: Phonenumber.PhoneNumber, fallbackRegion: String): ParsedPhone {
        val region = util.getRegionCodeForNumber(number) ?: fallbackRegion.uppercase(Locale.ROOT)
        return ParsedPhone(
            e164 = util.format(number, PhoneNumberUtil.PhoneNumberFormat.E164),
            nationalNumber = util.format(number, PhoneNumberUtil.PhoneNumberFormat.NATIONAL),
            internationalFormat = util.format(number, PhoneNumberUtil.PhoneNumberFormat.INTERNATIONAL),
            countryIso = region,
            countryName = countryName(region),
            callingCode = "+${number.countryCode}"
        )
    }

    fun formatInternational(e164: String): String = try {
        util.format(util.parse(e164, null), PhoneNumberUtil.PhoneNumberFormat.INTERNATIONAL)
    } catch (e: Exception) {
        e164
    }

    fun countryName(iso: String): String {
        val upper = iso.uppercase(Locale.ROOT)
        val name = Locale.Builder().setRegion(upper).build().displayCountry
        return name.ifBlank { upper }
    }

    fun supportedRegions(): List<Pair<String, String>> = util.supportedRegions
        .map { it to countryName(it) }
        .sortedBy { it.second.lowercase(Locale.ROOT) }

    fun isValidE164(e164: String): Boolean = try {
        util.isValidNumber(util.parse(e164, null))
    } catch (e: Exception) {
        false
    }
}
