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

package com.pedro.library.view

import android.content.ContextWrapper
import com.pedro.common.newSingleThreadExecutor
import com.pedro.encoder.input.gl.SurfaceManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

class GlStreamInterfaceTest {

  private val gl = GlStreamInterface(ContextWrapper(null))
  private val queue = LinkedBlockingQueue<Runnable>()
  private val worker = newSingleThreadExecutor(queue)
  private val resume = CountDownLatch(1)
  private val releases = AtomicInteger()
  private var onRelease: () -> Unit = {}

  init {
    // Start with an active executor and one fake surface. No camera or EGL driver is needed.
    val surface = object : SurfaceManager() {
      override fun release() {
        releases.incrementAndGet()
        onRelease()
      }
    }
    val fields = mapOf("threadQueue" to queue, "executor" to worker, "surfaceManager" to surface,
      "running" to AtomicBoolean(true))
    for ((name, value) in fields) {
      gl.javaClass.getDeclaredField(name).apply { isAccessible = true }.set(gl, value)
    }
  }

  @After
  fun tearDown() {
    resume.countDown()
    worker.shutdownNow()
  }

  @Test
  fun stop_twiceWhileReleasing_onlyTheGlWorkerReleasesTheSurface() {
    val entered = CountDownLatch(1)
    val finished = CountDownLatch(1)
    val glThread = worker.submit<Thread> { Thread.currentThread() }.get(2, TimeUnit.SECONDS)
    lateinit var releasedOn: Thread
    onRelease = {
      releasedOn = Thread.currentThread()
      entered.countDown()
      if (resume.await(3, TimeUnit.SECONDS)) finished.countDown()
    }

    assertTrue(gl.isRunning)
    gl.stop()
    assertTrue(entered.await(2, TimeUnit.SECONDS))
    gl.stop()
    resume.countDown()

    assertTrue(finished.await(2, TimeUnit.SECONDS))
    assertTrue(worker.awaitTermination(2, TimeUnit.SECONDS))
    assertSame(glThread, releasedOn)
    assertEquals(1, releases.get())
    assertFalse(gl.isRunning)
  }

  @Test
  fun stop_whileFrameIsBusy_keepsQueuedReleaseAndDropsStaleFrames() {
    val drawing = CountDownLatch(1)
    val staleFrames = AtomicInteger()
    val frame = worker.submit<Boolean> {
      drawing.countDown()
      resume.await(3, TimeUnit.SECONDS)
    }
    assertTrue(drawing.await(2, TimeUnit.SECONDS))
    worker.execute { staleFrames.incrementAndGet() }

    gl.stop()
    gl.stop()
    assertEquals(0, releases.get())
    resume.countDown()

    assertTrue(frame.get(2, TimeUnit.SECONDS))
    assertTrue(worker.awaitTermination(2, TimeUnit.SECONDS))
    assertEquals(0, staleFrames.get())
    assertEquals(1, releases.get())
  }
}
