/*
 * Copyright (C) 2024 pedroSG94.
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

package com.pedro.rtsp.rtp

import com.pedro.common.frame.MediaFrame
import com.pedro.rtsp.rtp.packets.AacPacket
import com.pedro.rtsp.rtsp.RtpFrame
import com.pedro.rtsp.utils.RtpConstants
import com.pedro.rtsp.utils.RtpTracks
import junit.framework.TestCase.assertEquals
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Test
import java.nio.ByteBuffer

/**
 * Created by pedro on 15/4/22.
 */
class AacPacketTest {

  @Test
  fun `GIVEN a ByteBuffer raw aac WHEN create a packet THEN get a RTP aac packet`() = runTest {
    val timestamp = 123456789L
    val fakeAac = ByteArray(300) { 0x00 }
    val rtpTracks = RtpTracks()
    val info = MediaFrame.Info(0, fakeAac.size, timestamp, false)
    val mediaFrame = MediaFrame(ByteBuffer.wrap(fakeAac), info, MediaFrame.Type.AUDIO)
    val aacPacket = AacPacket(rtpTracks.trackAudio).apply { setAudioInfo(44100) }
    aacPacket.setSSRC(123456789)
    val frames = mutableListOf<RtpFrame>()
    aacPacket.createAndSendPacket(mediaFrame) { frames.addAll(it) }

    val expectedRtp = byteArrayOf(-128, -31, 0, 1, 0, 83, 19, 92, 7, 91, -51, 21, 0, 16, 9, 96).plus(fakeAac)
    val expectedTimeStamp = 5444444L
    val expectedSize = RtpConstants.RTP_HEADER_LENGTH + info.size + 4
    val packetResult = RtpFrame(expectedRtp, expectedTimeStamp, expectedSize, rtpTracks.trackAudio)
    assertEquals(1, frames.size)
    assertEquals(packetResult, frames[0])
  }

  @Test
  fun `GIVEN aac bigger than a packet WHEN create packets THEN AU-size is the size of the whole frame`() = runTest {
    val fakeAac = ByteArray(2000) { it.toByte() }
    val info = MediaFrame.Info(0, fakeAac.size, 123456789L, false)
    val mediaFrame = MediaFrame(ByteBuffer.wrap(fakeAac), info, MediaFrame.Type.AUDIO)
    val aacPacket = AacPacket(RtpTracks().trackAudio).apply { setAudioInfo(44100) }
    val frames = mutableListOf<RtpFrame>()
    aacPacket.createAndSendPacket(mediaFrame) { frames.addAll(it) }

    assertEquals(2, frames.size)
    //RFC 3640 3.2.1.1: the AU-size of a fragment indicates the size of the entire Access Unit
    frames.forEach {
      val auHeader = ((it.buffer[14].toInt() and 0xFF) shl 8) or (it.buffer[15].toInt() and 0xFF)
      assertEquals(fakeAac.size, auHeader shr 3)
    }
    val payload = frames.fold(byteArrayOf()) { acc, frame -> acc + frame.buffer.drop(16) }
    assertArrayEquals(fakeAac, payload)
    //only the last fragment is marked
    assertEquals(listOf(0, 1), frames.map { (it.buffer[1].toInt() shr 7) and 1 })
  }
}
