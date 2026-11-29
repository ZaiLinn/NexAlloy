package io.github.nexalloy

/** Give only the module access to host libraries, without hooking host class loading. */
internal class HostLibraryClassLoader(
    parent: ClassLoader?,
    val host: ClassLoader,
    private val findModuleClass: (String) -> Class<*>,
) : ClassLoader(parent) {
    override fun findClass(name: String): Class<*> = try {
        findModuleClass(name)
    } catch (_: ClassNotFoundException) {
        host.loadClass(name)
    }
}
