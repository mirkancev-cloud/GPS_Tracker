package com.dannylombardo.gpstracker.data

import android.content.Context
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/**
 * Reads the text off a photo of a gas pump's display with ML Kit's text recognition, which
 * runs on the phone: the photo is never uploaded. Google Play services keeps the recognition
 * model up to date itself (the manifest asks for it at install), so the very first scan can
 * find it still downloading. What the text means is worked out by [PumpReading].
 */
object PumpPhoto {

    sealed interface Result {
        data class Read(val reading: PumpReading.Reading) : Result
        data class Failed(val message: String) : Result
    }

    /** Reads the saved receipt photo [name] (already upright and shrunk by [Receipts]). */
    suspend fun read(context: Context, name: String): Result {
        val bitmap = Receipts.load(context, name, maxEdge = Receipts.MAX_EDGE)
            ?: return Result.Failed("Couldn't open the photo.")
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        return try {
            val text = recognizer.process(InputImage.fromBitmap(bitmap, 0)).await()
            val lines = text.textBlocks.flatMap { block -> block.lines }.map { line ->
                val box = line.boundingBox
                PumpReading.TextLine(
                    line.text,
                    box?.left?.toFloat(),
                    box?.top?.toFloat(),
                    box?.right?.toFloat(),
                    box?.bottom?.toFloat(),
                )
            }
            Result.Read(PumpReading.readLines(lines))
        } catch (e: CancellationException) {
            throw e
        } catch (e: MlKitException) {
            if (e.errorCode == MlKitException.UNAVAILABLE) {
                Result.Failed("Text reading isn't ready yet: Google Play services is still setting it up. Try again in a minute.")
            } else {
                Result.Failed("Couldn't read the photo.")
            }
        } catch (e: Exception) {
            Result.Failed("Couldn't read the photo.")
        } finally {
            recognizer.close()
            bitmap.recycle()
        }
    }
}
