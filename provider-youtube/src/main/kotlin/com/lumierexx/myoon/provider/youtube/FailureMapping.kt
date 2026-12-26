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

/**
 * Maps extractor failures to the reasons Myōon shows to the user. Login, bot
 * checks and refusals are reported as-is: Myōon never tries to get around them.
 */
internal fun failureReason(e: Throwable): Reason = when (e) {
    is RefusedException -> Reason.REFUSED
    is SignInConfirmNotBotException, is ReCaptchaException -> Reason.BOT_CHECK
    is AgeRestrictedContentException -> Reason.LOGIN_REQUIRED
    is ContentNotAvailableException, is ContentNotSupportedException -> Reason.UNAVAILABLE
    is IOException -> Reason.NETWORK
    else -> e.cause?.let(::failureReason) ?: Reason.UNKNOWN
}
