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

package com.pedro.encoder.input.sources.video

import android.content.Context
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.TotalCaptureResult
import android.os.Build
import android.util.Range
import android.util.Size
import android.view.MotionEvent
import android.view.Surface
import android.view.View
import androidx.annotation.RequiresApi
import com.pedro.encoder.input.video.Camera2ApiManager
import com.pedro.encoder.input.video.Camera2ApiManager.ImageCallback
import com.pedro.encoder.input.video.CameraCallbacks
import com.pedro.encoder.input.video.CameraHelper
import com.pedro.encoder.input.video.FrameCapturedCallback
import com.pedro.encoder.input.video.facedetector.FaceDetectorCallback

/**
 * Created by pedro on 11/1/24.
 */
@RequiresApi(Build.VERSION_CODES.LOLLIPOP)
class Camera2Source(context: Context): VideoSource() {

  private val camera = Camera2ApiManager(context)
  private var facing = CameraHelper.Facing.BACK

  override fun create(width: Int, height: Int, fps: Int, rotation: Int): Boolean {
    val result = checkResolutionSupported(width, height)
    if (!result) {
      throw IllegalArgumentException("Unsupported resolution: ${width}x$height")
    }
    return true
  }

  override fun start(surfaceTexture: SurfaceTexture) {
    this.surfaceTexture = surfaceTexture
    if (isRunning()) return
    surfaceTexture.setDefaultBufferSize(width, height)
    camera.prepareCamera(surfaceTexture, width, height, fps, facing)
    camera.openCameraFacing(facing)
  }

  override fun stop() {
    camera.closeCamera()
  }

  override fun release() {}

  override fun isRunning(): Boolean = camera.isRunning

  private fun checkResolutionSupported(width: Int, height: Int): Boolean {
    if (width % 2 != 0 || height % 2 != 0) {
      throw IllegalArgumentException("width and height values must be divisible by 2")
    }
    val size = Size(width, height)
    val resolutions = if (facing == CameraHelper.Facing.BACK) {
      camera.cameraResolutionsBack
    } else camera.cameraResolutionsFront
    return if (camera.levelSupported == CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY) {
      //this is a wrapper of camera1 api. Only listed resolutions are supported
      resolutions.contains(size)
    } else {
      val widthList = resolutions.map { size.width }
      val heightList = resolutions.map { size.height }
      val maxWidth = widthList.maxOrNull() ?: 0
      val maxHeight = heightList.maxOrNull() ?: 0
      val minWidth = widthList.minOrNull() ?: 0
      val minHeight = heightList.minOrNull() ?: 0
      size.width in minWidth..maxWidth && size.height in minHeight..maxHeight
    }
  }

  fun switchCamera() {
    facing = if (facing == CameraHelper.Facing.BACK) {
      CameraHelper.Facing.FRONT
    } else {
      CameraHelper.Facing.BACK
    }
    if (isRunning()) {
      stop()
      surfaceTexture?.let {
        start(it)
      }
    }
  }

  fun getCameraFacing() = facing

  fun getCameraResolutions(facing: CameraHelper.Facing): List<Size> {
    val resolutions = if (facing == CameraHelper.Facing.FRONT) {
      camera.cameraResolutionsFront
    } else {
      camera.cameraResolutionsBack
    }
    return resolutions.toList()
  }

  fun setExposure(level: Int) {
    if (isRunning()) camera.exposure = level
  }

  fun getExposure(): Int {
    return if (isRunning()) camera.exposure else 0
  }

  fun enableLantern() {
    if (isRunning()) camera.enableLantern()
  }

  fun disableLantern() {
    if (isRunning()) camera.disableLantern()
  }

  fun isLanternEnabled(): Boolean {
    return if (isRunning()) camera.isLanternEnabled else false
  }

  fun enableAutoFocus(): Boolean {
    if (isRunning()) return camera.enableAutoFocus()
    return false
  }

  fun disableAutoFocus(): Boolean {
    if (isRunning()) return camera.disableAutoFocus()
    return false
  }

  fun isAutoFocusEnabled(): Boolean {
    return if (isRunning()) camera.isAutoFocusEnabled else false
  }

  fun tapToFocus(view: View, event: MotionEvent): Boolean {
    return camera.tapToFocus(view, event)
  }

  fun tapToMeterExposure(view: View, event: MotionEvent): Boolean {
    return if (isRunning()) camera.tapToMeterExposure(view, event) else false
  }

  fun tapToMeterWhiteBalance(view: View, event: MotionEvent): Boolean {
    return if (isRunning()) camera.tapToMeterWhiteBalance(view, event) else false
  }

  @JvmOverloads
  fun setZoom(event: MotionEvent, delta: Float = 0.1f) {
    if (isRunning()) camera.setZoom(event, delta)
  }

  fun setZoom(level: Float) {
    if (isRunning()) camera.zoom = level
  }

  fun getZoomRange(): Range<Float> = camera.zoomRange

  fun getZoom(): Float = camera.zoom

  fun enableFaceDetection(callback: FaceDetectorCallback): Boolean {
    return if (isRunning()) camera.enableFaceDetection(callback) else false
  }

  fun enableFrameCaptureCallback(frameCapturedCallback: FrameCapturedCallback?) {
    camera.enableFrameCaptureCallback(frameCapturedCallback)
  }

  fun disableFaceDetection() {
    if (isRunning()) camera.disableFaceDetection()
  }

  fun isFaceDetectionEnabled() = camera.isFaceDetectionEnabled()

  fun camerasAvailable(): Array<String> = camera.camerasAvailable

  fun getCurrentCameraId() = camera.getCurrentCameraId()

  fun openCameraId(id: String) {
    if (isRunning()) camera.reOpenCamera(id)
  }

  fun enableOpticalVideoStabilization(): Boolean {
    return if (isRunning()) camera.enableOpticalVideoStabilization() else false
  }

  fun disableOpticalVideoStabilization() {
    if (isRunning()) camera.disableOpticalVideoStabilization()
  }

  fun isOpticalVideoStabilizationEnabled() = camera.isOpticalStabilizationEnabled

  fun enableVideoStabilization(): Boolean {
    return if (isRunning()) camera.enableVideoStabilization() else false
  }

  fun disableVideoStabilization() {
    if (isRunning()) camera.disableVideoStabilization()
  }

  fun isVideoStabilizationEnabled() = camera.isVideoStabilizationEnabled

  fun enableAutoExposure(): Boolean {
    return if (isRunning()) camera.enableAutoExposure() else false
  }

  fun disableAutoExposure() {
    if (isRunning()) camera.disableAutoExposure()
  }

  fun isAutoExposureEnabled() = camera.isAutoExposureEnabled

  /**
   * Lock auto exposure to the current value. The camera will stop adjusting exposure
   * automatically (useful to avoid exposure changes produced by faces or lighting changes).
   * @return true if success, false if fail (not supported or called before start camera)
   */
  fun enableExposureLock(): Boolean {
    return if (isRunning()) camera.enableExposureLock() else false
  }

  fun disableExposureLock() {
    if (isRunning()) camera.disableExposureLock()
  }

  fun isExposureLockEnabled() = camera.isExposureLockEnabled

  fun enableWhiteBalanceLock(): Boolean {
    return if (isRunning()) camera.enableWhiteBalanceLock() else false
  }

  fun disableWhiteBalanceLock() {
    if (isRunning()) camera.disableWhiteBalanceLock()
  }

  fun isWhiteBalanceLockEnabled() = camera.isWhiteBalanceLockEnabled

  @JvmOverloads
  fun addImageListener(
    format: Int,
    maxImages: Int,
    autoClose: Boolean = true,
    listener: ImageCallback
  ) {
    val w = if (rotation == 90 || rotation == 270) height else width
    val h = if (rotation == 90 || rotation == 270) width else height
    camera.addImageListener(w, h, format, maxImages, autoClose, listener)
  }

  fun removeImageListener() {
    camera.removeImageListener()
  }

  @RequiresApi(Build.VERSION_CODES.P)
  fun physicalCamerasAvailable() = camera.getPhysicalCamerasAvailable()

  @RequiresApi(Build.VERSION_CODES.P)
  fun openPhysicalCamera(id: String?) {
    camera.openPhysicalCamera(id)
  }

  fun setCameraCallback(callbacks: CameraCallbacks?) {
    camera.setCameraCallbacks(callbacks)
  }

  /**
   * @param mode value from CameraCharacteristics.AWB_MODE_*
   */
  fun enableAutoWhiteBalance(mode: Int) = camera.enableAutoWhiteBalance(mode)

  fun disableAutoWhiteBalance() {
    camera.disableAutoWhiteBalance()
  }

  fun isAutoWhiteBalanceEnabled() = camera.isAutoWhiteBalanceEnabled

  fun getWhiteBalance() = camera.getWhiteBalance()

  fun getAutoWhiteBalanceModesAvailable() = camera.getAutoWhiteBalanceModesAvailable()

  fun setColorCorrectionGains(red: Float, greenEven: Float, greenOdd: Float, blue: Float) =
    camera.setColorCorrectionGains(red, greenEven, greenOdd, blue)

  @JvmOverloads
  fun getMaxSupportedFps(size: Size?, facing: CameraHelper.Facing = getCameraFacing()): Int {
    return camera.getSupportedFps(size, facing).maxOfOrNull { it.upper } ?: 30
  }

  /**
   * Set the required resolution for the camera.
   * Must be called before prepareVideo or changeVideoSource. Otherwise it will be ignored.
   */
  fun setRequiredResolution(size: Size?) {
    size?.let { checkResolutionSupported(it.width, it.height) }
    camera.setRequiredResolution(size)
  }

  /**
   * Add a callback to detect the camera availability.
   * Set null value to remove the callback
   */
  fun setAvailabilityCallback(callback: CameraManager.AvailabilityCallback?) {
    camera.setAvailabilityCallback(callback)
  }

  /**
   * Re start camera if possible, return true or false depend if can do it or not.
   */
  fun restart(): Boolean {
    if (isRunning()) camera.reOpenCamera(camera.getCurrentCameraId())
    else if (camera.isPrepared) camera.openCameraId(camera.getCurrentCameraId())
    else return false
    return true
  }

  /**
   * @return true of false depend if success or fail to do it.
   *
   * Set custom values to the camera.
   * Need to be called after start or it will return false.
   * Build and apply are done by the library automatically.
   *
   * For example, if you want disable autoExposure:
   *
   * camera.setCustomRequest { builder ->
   *   builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
   * }
   */
  fun setCustomRequest(request: (CaptureRequest.Builder) -> Unit): Boolean {
    return camera.setCustomRequest(request)
  }

  fun setCustomOnCaptureCompletedCallback(
    callback: ((CameraCaptureSession, CaptureRequest, TotalCaptureResult) -> Unit)?
  ) {
    camera.setCustomOnCaptureCompletedCallback(callback)
  }

  fun setDynamicFps(enabled: Boolean) {
    camera.dynamicFps = enabled
  }

  /**
   * Pause camera repeating capture requests without closing the session.
   */
  fun pauseRepeating(): Boolean = camera.pauseRepeating()

  /**
   * Resume camera repeating capture requests after [pauseRepeating].
   */
  fun resumeRepeating(): Boolean = camera.resumeRepeating()
  
  /**
   * Set the Camera2 capture request template (e.g. [android.hardware.camera2.CameraDevice.TEMPLATE_RECORD]
   * or [android.hardware.camera2.CameraDevice.TEMPLATE_PREVIEW]).
   */
  fun setTemplateType(templateType: Int) {
    camera.templateType = templateType
  }

  /**
   * Set a callback invoked when creating the initial [CaptureRequest.Builder] (and on camera switches)
   * so callers can configure tonemap, antibanding, EV, etc. before the first frame.
   */
  fun setInitialRequestCustomizer(
    customizer: ((CaptureRequest.Builder, CameraCharacteristics?) -> Unit)?
  ) {
    camera.setInitialRequestCustomizer(customizer)
  }

  /**
   * Set an optional secondary [Surface] to receive camera frames directly from the
   * Camera2 capture session alongside the primary RootEncoder [SurfaceTexture].
   */
  fun setSecondarySurface(surface: Surface?) {
    camera.setSecondarySurface(surface)
  }
}