package com.mradio.app

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The release smoke exercises a real app controller with no queued item and a
 * restored favourite. These source contracts also guard against the Media3
 * 1.11 deprecated empty-command sentinel and accidentally granting an
 * untrusted caller mutation capabilities in the exported media service.
 */
class ControllerConnectionContractTest {
    private val source = listOf(
        File("src/main/java/com/mradio/app/PlaybackService.kt"),
        File("app/src/main/java/com/mradio/app/PlaybackService.kt")
    ).first { it.isFile }.readText()

    private fun connection() = source.substringAfter("override fun onConnectAsync(")
        .substringBefore("override fun onCustomCommand(")

    @Test fun negotiatesControllerAwarePlayerCommandsWithoutLegacySentinel() {
        assertTrue(source.contains("override fun onConnectAsync("))
        assertFalse(source.contains("override fun onConnect("))
        assertFalse(connection().contains("super.onConnect"))
        assertTrue(connection().contains("AcceptedResultBuilder(session, controller)"))
        assertTrue(connection().contains("val base = builder.build()"))
        assertFalse(connection().contains("AcceptedResultBuilder(session)"))
        assertFalse(connection().contains("controller.packageName"))
        assertFalse(connection().contains("setAvailablePlayerCommands("))
        assertTrue(connection().contains("Futures.immediateFuture("))
    }

    @Test fun untrustedControllersKeepReadOnlyDefaultsAndCannotMutateStations() {
        val connect = connection()
        val restriction = connect.indexOf("if (!controller.isTrusted) return Futures.immediateFuture(base)")
        val grant = connect.indexOf("builder.setAvailableSessionCommands(")
        assertTrue(restriction >= 0 && grant > restriction)
        listOf("NEXT", "PREVIOUS", "EXIT", "FAVOURITE", "SLEEP").forEach {
            assertTrue(connect.indexOf(".add(StationCommands.$it)") > grant)
        }

        val commands = source.substringAfter("override fun onCustomCommand(")
            .substringBefore("override fun onGetLibraryRoot(")
        val trustCheck = commands.indexOf("if (!controller.isTrusted)")
        val denial = commands.indexOf("SessionError.ERROR_PERMISSION_DENIED")
        val mutation = commands.indexOf("when (customCommand.customAction)")
        assertTrue(trustCheck >= 0 && denial > trustCheck && mutation > denial)
    }
}
