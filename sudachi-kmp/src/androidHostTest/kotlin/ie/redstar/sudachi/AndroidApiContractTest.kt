package ie.redstar.sudachi

import ie.redstar.sudachi.internal.SudachiJni
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AndroidApiContractTest {
    @Test
    fun jniEntryPointMethodsExistForProguardKeepRule() {
        val methods = SudachiJni::class.java.declaredMethods.map { it.name }.toSet()
        assertTrue("nativeCreate" in methods)
        assertTrue("nativeCreateFromPath" in methods)
        assertTrue("nativeAnalyzeMode" in methods)
        assertTrue("nativeFree" in methods)
        assertEquals("ie.redstar.sudachi.internal.SudachiJni", SudachiJni::class.java.name)
    }
}
