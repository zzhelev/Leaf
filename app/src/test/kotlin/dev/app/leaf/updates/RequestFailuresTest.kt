// SPDX-FileCopyrightText: 2026 Zhelyazko Zhelev
// SPDX-License-Identifier: AGPL-3.0-only

package dev.app.leaf.updates

import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.nio.channels.UnresolvedAddressException

class RequestFailuresTest {
    /** What Leaf 1.11.1's update download failed with, as Ktor wrote it. */
    private val signedUrl = "https://release-assets.githubusercontent.com/github-production-release-asset/1401737684/" +
        "485e8d18-8790-4dff-85d7-2c38fc256d52?sp=r&sv=2018-11-09&sr=b&spr=https&se=2026-12-04T09%3A14%3A02Z" +
        "&rscd=attachment%3B+filename%3DLeaf-1.11.1-macos-arm64.dmg&sig=UFLQJKGC4JnWxeFNgrL77DgaePZwSjOlV0xPevNElr4%3D" +
        "&jwt=eyJ0eXAiOiJKV1QiLCJhbGciOiJIUzI1NiJ9.eyJpc3MiOiJnaXRodWIuY29tIn0.c4mVAynKByTufzhPLWx5AFNTbCoE01zK3qmafMVKwIU"

    @Test
    fun `a whole request that took too long says so, without its URL`() {
        assertEquals(
            "github.com took too long to answer. Check your connection, then try again.",
            requestFailureReason("github.com", HttpRequestTimeoutException(signedUrl, null)),
        )
    }

    @Test
    fun `a connection that went quiet says for how long`() {
        // A URL with "connect" in it doesn't make it a connection that wasn't made
        val ktors = SocketTimeoutException("Socket timeout has expired [url=https://connect.example/a, socket_timeout=30000] ms")

        for (e in listOf(ktors, SocketTimeoutException("Read timed out"), SocketTimeoutException("timeout"))) {
            assertEquals(
                "github.com stopped answering for 30 seconds. Check your connection, then try again.",
                requestFailureReason("github.com", e),
            )
        }
    }

    @Test
    fun `a connection that wasn't made, by Ktor or by OkHttp through a proxy`() {
        val ktors = ConnectTimeoutException("Connect timeout has expired [url=$signedUrl, connect_timeout=10000 ms]")

        for (e in listOf(ktors, SocketTimeoutException("Connect timed out"))) {
            assertEquals(
                "Couldn't connect to github.com. Check your connection, then try again.",
                requestFailureReason("github.com", e),
            )
        }
    }

    @Test
    fun `an address that isn't found, as offline`() {
        for (e in listOf(UnresolvedAddressException(), UnknownHostException("github.com"))) {
            assertEquals("Couldn't find the address of github.com.", requestFailureReason("github.com", e))
        }
    }

    @Test
    fun `any other failure keeps its message, with URLs cut to their host`() {
        assertEquals(
            "Couldn't reach github.com: Connection reset while reading release-assets.githubusercontent.com.",
            requestFailureReason("github.com", IOException("Connection reset while reading $signedUrl.")),
        )
        assertEquals(
            "Couldn't reach github.com: Something failed.",
            requestFailureReason("github.com", IOException("Something failed [url=$signedUrl, other=1]")),
        )
        assertEquals("Couldn't reach github.com: EOFException.", requestFailureReason("github.com", java.io.EOFException()))
    }

    @Test
    fun `details say what Leaf runs on, what it did, how far it got, and the exception, without URL queries`() {
        val e = IOException("Request failed [url=$signedUrl]", java.net.SocketException("Connection reset"))

        val details = requestFailureDetails(
            "Downloading https://github.com/zzhelev/Leaf/releases/download/leaf-1.11.1/Leaf-1.11.1-macos-arm64.dmg",
            e,
            listOf(downloadStoppedAt(15_040_000_000, 41_234_567, 183_289_423)),
        ).lines()

        assertEquals(dev.app.leaf.runtimeDescription(), details[0])
        assertEquals(
            listOf(
                "Downloading https://github.com/zzhelev/Leaf/releases/download/leaf-1.11.1/Leaf-1.11.1-macos-arm64.dmg",
                "Stopped after 15.0 s, at 41.2 of 183.3 MB",
                "java.io.IOException: Request failed [url=https://release-assets.githubusercontent.com/" +
                    "github-production-release-asset/1401737684/485e8d18-8790-4dff-85d7-2c38fc256d52]",
                "Caused by: java.net.SocketException: Connection reset",
            ),
            details.drop(1),
        )
    }

    @Test
    fun `details without an exception, and an exception without a message`() {
        assertEquals(
            listOf("Fetching https://github.com/a/b", "Answered 503 Service Unavailable"),
            requestFailureDetails("Fetching https://github.com/a/b?x=1#f", more = listOf("Answered 503 Service Unavailable"))
                .lines().drop(1),
        )
        assertEquals(
            listOf("Checking https://x.example/latest.json", "java.io.EOFException"),
            requestFailureDetails("Checking https://x.example/latest.json", java.io.EOFException()).lines().drop(1),
        )
    }
}
