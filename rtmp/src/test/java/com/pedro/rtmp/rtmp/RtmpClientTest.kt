/*
 * Copyright (C) 2026 pedroSG94.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.pedro.rtmp.rtmp

import com.pedro.common.ConnectChecker
import com.pedro.rtmp.amf.AmfNull
import com.pedro.rtmp.amf.AmfObject
import com.pedro.rtmp.rtmp.message.Command
import com.pedro.rtmp.rtmp.message.MessageType
import com.pedro.rtmp.FakeRtmpSocket
import com.pedro.rtmp.utils.RtmpConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.timeout
import org.mockito.kotlin.verify
import java.io.DataInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
class RtmpClientTest {

  private val handshakeSize = 1536
  private val setChunkSize = MessageType.SET_CHUNK_SIZE.mark.toInt()
  private lateinit var server: ServerSocket
  private val executor = Executors.newSingleThreadExecutor()

  @Before
  fun setup() {
    Dispatchers.setMain(Dispatchers.Unconfined)
    server = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1")).apply { soTimeout = 5000 }
  }

  @After
  fun teardown() {
    server.close()
    executor.shutdownNow()
    Dispatchers.resetMain()
  }

  @Test
  fun `GIVEN custom write chunk size WHEN server request adobe auth THEN send chunk size in each connection`() {
    checkChunkSizeInEachConnection(listOf(
      "[ AccessManager.Reject ] : [ code=403 need auth; authmod=adobe ] : ",
      "[ AccessManager.Reject ] : [ authmod=adobe ] : ?reason=needauth&user=user&salt=abc&challenge=def&opaque=def"
    ))
  }

  @Test
  fun `GIVEN custom write chunk size WHEN server request llnw auth THEN send chunk size in each connection`() {
    checkChunkSizeInEachConnection(listOf(
      "[ AccessManager.Reject ] : [ authmod=llnw ] : ?reason=needauth&user=user&nonce=abc"
    ))
  }

  /**
   * Each error description forces the client to open a new connection.
   */
  private fun checkChunkSizeInEachConnection(errors: List<String>) {
    val received = executor.submit<List<Pair<Int, Int>>> {
      val result = mutableListOf<Pair<Int, Int>>()
      (0..errors.size).forEach { i ->
        server.accept().use { socket ->
          socket.soTimeout = 5000
          result.add(readFirstMessage(socket))
          errors.getOrNull(i)?.let {
            socket.getOutputStream().write(createConnectError(it))
            //wait until the client closes this connection
            while (socket.getInputStream().read() != -1) { }
          }
        }
      }
      result
    }
    val connectChecker = mock<ConnectChecker>()
    val client = RtmpClient(connectChecker)
    client.setAuthorization("user", "password")
    client.setWriteChunkSize(4096)
    client.connect("rtmp://127.0.0.1:${server.localPort}/live/stream")
    try {
      val expected = List(errors.size + 1) { setChunkSize to 4096 }
      assertEquals(expected, received.get(10, TimeUnit.SECONDS))
    } finally {
      //the server closed the last connection, wait until the connect job ends
      verify(connectChecker, timeout(5000)).onConnectionFailed(any())
      client.disconnect()
      //disconnect is async, wait for it before reset the main dispatcher
      verify(connectChecker, timeout(5000)).onDisconnect()
    }
  }

  /**
   * Do the handshake and return the type of the first message and the first 4 bytes of its body.
   */
  private fun readFirstMessage(socket: Socket): Pair<Int, Int> {
    val input = DataInputStream(socket.getInputStream())
    val output = socket.getOutputStream()
    val c0c1 = ByteArray(1 + handshakeSize).also { input.readFully(it) }
    output.write(c0c1 + c0c1.copyOfRange(1, c0c1.size)) //S0, S1 and S2
    output.flush()
    input.readFully(ByteArray(handshakeSize)) //C2
    val header = ByteArray(12).also { input.readFully(it) }
    val body = ByteArray(4).also { input.readFully(it) }
    return header[7].toInt() to ByteBuffer.wrap(body).int
  }

  private fun createConnectError(description: String): ByteArray = runBlocking {
    val socket = FakeRtmpSocket()
    val info = AmfObject().apply { setProperty("description", description) }
    val command = Command("_error", 1)
    command.addData(AmfNull())
    command.addData(info)
    command.writeHeader(socket)
    command.writeBody(socket, RtmpConfig.DEFAULT_CHUNK_SIZE)
    socket.output.toByteArray()
  }
}
