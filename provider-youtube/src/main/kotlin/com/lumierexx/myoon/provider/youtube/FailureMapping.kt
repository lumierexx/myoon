// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.provider.youtube

import com.lumierexx.myoon.core.provider.StreamResolveException.Reason
import java.io.IOException
import org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.ContentNotSupportedException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException

/** YouTube answered HTTP 403: no, without a reason. It does so to an internet connection that asked for too much. */
internal class RefusedException : IOException("YouTube refused the request (HTTP 403)")

private val BOT = Regex("\\bbot\\b", RegexOption.IGNORE_CASE)
private val LOGIN = Regex("LOGIN_REQUIRED|AGE_\\w+_REQUIRED|\\bsign in\\b|\\blog ?in\\b", RegexOption.IGNORE_CASE)
private val TOO_MUCH = Regex("try again later|lagi nanti|reloaded|muat ulang", RegexOption.IGNORE_CASE)

/**
 * What YouTube said about a song it does not give out: `Got error <status>: "<its words>"`. The words come in the
 * language of the app, and the extractor knows only the English ones. Anything that may be a bot check, a login or a
 * refusal is taken for one: a song that is "not available" is passed over, and those never are.
 */
private fun saidReason(said: String): Reason = when {
    BOT in said -> Reason.BOT_CHECK
    LOGIN in said -> Reason.LOGIN_REQUIRED
    TOO_MUCH in said -> Reason.REFUSED
    else -> Reason.UNAVAILABLE
}

/**
 * Maps extractor failures to the reasons Myōon shows to the user. Login, bot
 * checks and refusals are reported as-is: Myōon never tries to get around them.
 */
internal fun failureReason(e: Throwable): Reason = when (e) {
    is RefusedException -> Reason.REFUSED
    is SignInConfirmNotBotException, is ReCaptchaException -> Reason.BOT_CHECK
    is AgeRestrictedContentException -> Reason.LOGIN_REQUIRED
    // Its subclasses say what it is: private, paid for, not in this country, an account that is gone.
    is ContentNotAvailableException -> if (e.javaClass == ContentNotAvailableException::class.java) saidReason(e.message.orEmpty()) else Reason.UNAVAILABLE
    is ContentNotSupportedException -> Reason.UNAVAILABLE
    is IOException -> Reason.NETWORK
    else -> e.cause?.let(::failureReason) ?: Reason.UNKNOWN
}
