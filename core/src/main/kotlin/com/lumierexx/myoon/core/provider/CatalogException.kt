// SPDX-License-Identifier: GPL-3.0-or-later
package com.lumierexx.myoon.core.provider

/** Why a catalog request (search, lookup) failed. Shares reasons with stream resolving. */
class CatalogException(
    val reason: StreamResolveException.Reason,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)
