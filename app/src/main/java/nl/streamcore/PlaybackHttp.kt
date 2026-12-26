package nl.streamcore

import okhttp3.Interceptor
import okhttp3.OkHttpClient

/** Catalog import and playback identify themselves identically; providers may filter library defaults. */
internal const val PROVIDER_USER_AGENT="StreamCore/0.1.1"

/**
 * Providers commonly hand a stream over to another server, also from HTTPS to HTTP or back. Such a
 * redirect is followed, but every hop must satisfy the source policy: without the user's explicit
 * HTTP permission no request is sent over an unencrypted connection.
 */
internal fun playbackHttpClient(allowHttp:Boolean,configure:OkHttpClient.Builder.()->Unit={}):OkHttpClient{
    val policy=Interceptor{chain->
        if(!allowHttp && !chain.request().url.isHttps)throw StreamPolicyException()
        chain.proceed(chain.request())
    }
    return OkHttpClient.Builder().followSslRedirects(true).addInterceptor(policy).withDemoProvider().addNetworkInterceptor(policy).apply(configure).build()
}

/** Never contains a URL: stream addresses hold account details. */
internal fun playbackFailureCode(code:Int,httpStatus:Int?):String =
    tr("Foutcode {0}",code)+(httpStatus?.let{tr(" · HTTP {0}",it)} ?: "")+"."
internal fun playbackFailureHint(httpStatus:Int?,httpBlocked:Boolean):String?=when{
    httpBlocked->tr("De provider verwijst door naar een onbeveiligde HTTP-verbinding. Sta HTTP toe bij deze bron om af te spelen.")
    httpStatus==null->null
    httpStatus==401 || httpStatus==403->tr("De provider weigert deze stream. Controleer je abonnement, het aantal gelijktijdige verbindingen en een eventuele VPN.")
    httpStatus==404 || httpStatus==410->tr("De provider kent deze stream niet meer. Synchroniseer de bron opnieuw.")
    httpStatus==456->tr("De provider weigert deze verbinding. Dit gebeurt vaak als er een VPN actief is: zet die uit en probeer het opnieuw.")
    httpStatus==429 || httpStatus==458->tr("De provider meldt te veel verbindingen of aanvragen. Sluit andere streams en probeer het straks opnieuw.")
    httpStatus in 300..399->tr("De provider verwijst door zonder bruikbaar adres.")
    httpStatus>=500->tr("De server van de provider heeft een storing.")
    else->tr("De provider weigert deze aanvraag.")
}
