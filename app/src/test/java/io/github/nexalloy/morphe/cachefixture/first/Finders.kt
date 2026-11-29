package io.github.nexalloy.morphe.cachefixture.first

internal val duplicateFinder: Nothing
    get() = error("Key generation must not evaluate the finder")
