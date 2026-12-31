package com.mailphonemanager.app.data.temp

import com.mailphonemanager.app.network.TempPhoneApi
import com.mailphonemanager.app.network.TempPhoneCountry
import com.mailphonemanager.app.network.TempPhoneNumber
import com.mailphonemanager.app.network.TempPhoneSmsResponse

/**
 * Números públicos temporários via API aberta getvirtualphonenumber.com (sem chave, sem conta).
 * As caixas são compartilhadas: qualquer pessoa pode ler as SMS do mesmo número.
 */
class TempPhoneRepository(private val api: TempPhoneApi) {

    suspend fun countries(): Result<List<TempPhoneCountry>> = runCatching {
        api.countries().countries.filter { it.numbersOnline > 0 || it.numbersUsed > 0 }
    }

    suspend fun numbers(countrySlug: String?): Result<List<TempPhoneNumber>> = runCatching {
        api.numbers(countrySlug?.takeIf { it.isNotBlank() }, 100).numbers
    }

    suspend fun sms(number: String): Result<TempPhoneSmsResponse> = runCatching {
        api.sms(number, 50)
    }
}
