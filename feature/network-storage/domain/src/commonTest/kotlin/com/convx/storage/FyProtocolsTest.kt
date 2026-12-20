package com.convx.storage

import com.convx.storage.domain.NetworkProtocol
import com.convx.storage.domain.NetworkServer
import com.convx.storage.domain.SourceCredentials
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FyProtocolsTest {
    @Test
    fun subsonicServerNormalizesUrlAndAuthMode() {
        val server = NetworkServer.create(
            protocol = NetworkProtocol.SUBSONIC,
            name = "Home Navidrome",
            address = "https://music.local:4533/",
            credentials = SourceCredentials("alice", "secret"),
            id = "nav1",
            useLegacyAuth = false,
        ) as NetworkServer.Subsonic

        assertEquals("https://music.local:4533/", server.address)
        assertFalse(server.useLegacyAuth)
    }

    @Test
    fun ftpAndFtpsServerValidation() {
        val ftps = NetworkServer.create(
            protocol = NetworkProtocol.FTP,
            name = "NAS FTPS",
            address = "ftps://192.168.1.5:2121/Music/FLAC",
            credentials = SourceCredentials("user", "pass"),
            id = "ftp1",
            passiveMode = true,
        ) as NetworkServer.Ftp

        assertEquals("192.168.1.5", ftps.host)
        assertEquals(2121, ftps.port)
        assertEquals("Music/FLAC", ftps.folder)
        assertTrue(ftps.useFtps)
        assertTrue(ftps.passiveMode)
        assertEquals("ftps://192.168.1.5:2121/Music/FLAC/", ftps.address)
    }

    @Test
    fun smbGuestCredentialsAllowed() {
        val smb = NetworkServer.create(
            protocol = NetworkProtocol.SMB,
            name = "Guest Share",
            address = "smb://192.168.1.20/music",
            credentials = SourceCredentials(),
            id = "smb1",
        ) as NetworkServer.Smb

        assertEquals("192.168.1.20", smb.host)
        assertEquals(445, smb.port)
        assertEquals("music", smb.share)
    }
}
