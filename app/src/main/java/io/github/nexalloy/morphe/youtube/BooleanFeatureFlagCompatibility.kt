package io.github.nexalloy.morphe.youtube

/**
 * Some hook bridges reject a correctly boxed flag ID before invoking the host.
 * Recover only that exact bridge validation failure, using the host-supplied default.
 * Host exceptions and unrelated signature/type errors must retain their throwable.
 */
internal fun boxedLongBooleanFlagDefault(
    error: Throwable?, methodName: String, args: Array<out Any?>,
): Boolean? {
    if (error !is IllegalArgumentException || args.size < 2 || args[args.size - 2] !is Long) return null
    val origin = error.stackTrace.firstOrNull()?.methodName
    if (origin != "proceed" && origin != "proceedWith") return null
    val expected = "method $methodName argument ${args.size - 1} has type long, got java.lang.Long"
    if (error.message != expected) return null
    return args.lastOrNull() as? Boolean
}
