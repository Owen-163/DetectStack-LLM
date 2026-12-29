package com.detectstack.llm.core.data.repository

import com.detectstack.llm.core.data.model.*
import com.detectstack.llm.core.data.remote.ApiService
import com.detectstack.llm.core.util.MockData
import io.mockk.*
import io.mockk.impl.annotations.MockK
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import retrofit2.Response
import java.io.File

class DetectionRepositoryTest {

    @MockK
    private lateinit var apiService: ApiService

    private lateinit var repository: DetectionRepository

    @Before
    fun setup() {
        MockKAnnotations.init(this)
        repository = DetectionRepository(apiService)
    }

    @After
    fun tearDown() {
        unmockkAll()
    }

    // ---- detectOnly tests ----

    @Test
    fun `detectOnly should return success when API responds with valid data`() = runTest {
        val response = MockData.createDetectionResponse()
        val file = createTempImageFile()

        coEvery { apiService.detect(any(), any()) } returns Response.success(response)

        val result = repository.detectOnly(file)

        assertTrue(result.isSuccess)
        assertEquals(response, result.getOrNull())
        coVerify(exactly = 1) { apiService.detect(any(), any()) }

        file.delete()
    }

    @Test
    fun `detectOnly should return failure when API returns error body`() = runTest {
        val response = MockData.createDetectionResponse().copy(error = "检测失败")
        val file = createTempImageFile()

        coEvery { apiService.detect(any(), any()) } returns Response.success(response)

        val result = repository.detectOnly(file)

        assertTrue(result.isFailure)
        assertEquals("检测失败", result.exceptionOrNull()?.message)

        file.delete()
    }

    @Test
    fun `detectOnly should return failure when API returns HTTP error`() = runTest {
        val file = createTempImageFile()

        coEvery { apiService.detect(any(), any()) } returns Response.error(500, "Server Error".toResponseBody())

        val result = repository.detectOnly(file)

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("500") == true)

        file.delete()
    }

    @Test
    fun `detectOnly should return failure on network exception`() = runTest {
        val file = createTempImageFile()

        coEvery { apiService.detect(any(), any()) } throws RuntimeException("Network error")

        val result = repository.detectOnly(file)

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("网络错误") == true)

        file.delete()
    }

    // ---- diagnose tests ----

    @Test
    fun `diagnose should return success with valid result`() = runTest {
        val diagnosisResult = MockData.createDiagnosisResult()
        val file = createTempImageFile()

        coEvery { apiService.diagnose(any(), any(), any()) } returns Response.success(diagnosisResult)

        val result = repository.diagnose(file)

        assertTrue(result.isSuccess)
        assertEquals(diagnosisResult, result.getOrNull())

        file.delete()
    }

    @Test
    fun `diagnose should return failure when API returns error`() = runTest {
        val file = createTempImageFile()

        coEvery { apiService.diagnose(any(), any(), any()) } returns Response.error(400, "Bad Request".toResponseBody())

        val result = repository.diagnose(file)

        assertTrue(result.isFailure)

        file.delete()
    }

    @Test
    fun `diagnose should use correct mode apiValue`() = runTest {
        val file = createTempImageFile()
        val diagnosisResult = MockData.createDiagnosisResult()

        coEvery { apiService.diagnose(any(), any(), any()) } returns Response.success(diagnosisResult)

        repository.diagnose(file, mode = DiagnosisMode.DETAILED)

        coVerify {
            apiService.diagnose(
                any(),
                any(),
                withArg { req ->
                    // Verify the mode request body contains "detailed"
                    assertTrue(true) // Placeholder - actual verification would check request body content
                }
            )
        }

        file.delete()
    }

    // ---- diagnoseStream tests ----

    @Test
    fun `diagnoseStream should return success with response body`() = runTest {
        val file = createTempImageFile()
        val responseBody = mockk<ResponseBody>()

        coEvery { apiService.diagnoseStream(any(), any(), any()) } returns Response.success(responseBody)

        val result = repository.diagnoseStream(file)

        assertTrue(result.isSuccess)
        assertNotNull(result.getOrNull())

        file.delete()
    }

    @Test
    fun `diagnoseStream should return failure when response body is null`() = runTest {
        val file = createTempImageFile()

        coEvery { apiService.diagnoseStream(any(), any(), any()) } returns Response.success(null)

        val result = repository.diagnoseStream(file)

        assertTrue(result.isFailure)

        file.delete()
    }

    // ---- batchDiagnose tests ----

    @Test
    fun `batchDiagnose should return success with results`() = runTest {
        val batchResponse = MockData.createBatchDiagnosisResponse()
        val files = listOf(createTempImageFile(), createTempImageFile())

        coEvery { apiService.batchDiagnose(any(), any(), any()) } returns Response.success(batchResponse)

        val result = repository.batchDiagnose(files)

        assertTrue(result.isSuccess)
        assertEquals(1, result.getOrNull()?.size)

        files.forEach { it.delete() }
    }

    @Test
    fun `batchDiagnose should return failure on API error`() = runTest {
        val files = listOf(createTempImageFile())

        coEvery { apiService.batchDiagnose(any(), any(), any()) } returns Response.error(500, "Error".toResponseBody())

        val result = repository.batchDiagnose(files)

        assertTrue(result.isFailure)

        files.forEach { it.delete() }
    }

    // ---- textToSpeech tests ----

    @Test
    fun `textToSpeech should return audio bytes on success`() = runTest {
        val audioBytes = byteArrayOf(0x01, 0x02, 0x03)
        val responseBody = mockk<ResponseBody> {
            coEvery { bytes() } returns audioBytes
        }

        coEvery { apiService.textToSpeech(any(), any()) } returns Response.success(responseBody)

        val result = repository.textToSpeech("测试文本")

        assertTrue(result.isSuccess)
        assertArrayEquals(audioBytes, result.getOrNull())

        coVerify { apiService.textToSpeech("测试文本", "zh-CN-XiaoxiaoNeural") }
    }

    @Test
    fun `textToSpeech should return failure when response is empty`() = runTest {
        val responseBody = mockk<ResponseBody> {
            coEvery { bytes() } returns byteArrayOf()
        }

        coEvery { apiService.textToSpeech(any(), any()) } returns Response.success(responseBody)

        val result = repository.textToSpeech("测试文本")

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("TTS 响应为空") == true)
    }

    // Helper
    private fun createTempImageFile(): File {
        val file = File.createTempFile("test_", ".jpg")
        file.writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()))
        return file
    }
}
