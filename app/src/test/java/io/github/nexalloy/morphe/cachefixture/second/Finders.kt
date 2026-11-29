package io.github.nexalloy.morphe.cachefixture.second

internal val duplicateFinder: Nothing
    get() = error("Key generation must not evaluate the finder")
