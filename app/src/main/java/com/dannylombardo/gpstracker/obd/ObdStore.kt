package com.dannylombardo.gpstracker.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.util.Log
import androidx.core.content.edit
import com.dannylombardo.gpstracker.R
import com.dannylombardo.gpstracker.tracking.Permissions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

/** The on/off switch, the chosen adapter, the code table and the history file for reading trouble codes. */
object ObdStore {
    private const val TAG = "Obd"
    private const val FILE = "obd"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_ADAPTER = "adapter_address"
    private const val HISTORY_FILE = "obd_history.json"

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Off unless turned on. */
    fun isEnabled(context: Context) = prefs(context).getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, on: Boolean) = prefs(context).edit { putBoolean(KEY_ENABLED, on) }

    fun adapterAddress(context: Context): String? = prefs(context).getString(KEY_ADAPTER, null)

    fun setAdapterAddress(context: Context, address: String) = prefs(context).edit { putString(KEY_ADAPTER, address) }

    /** The code meanings in the phone's language (raw/obd_codes.tsv, raw-fr/obd_codes.tsv). */
    fun table(context: Context): Map<String, String> = try {
        DtcMeanings.parseTable(context.resources.openRawResource(R.raw.obd_codes).bufferedReader().use { it.readText() })
    } catch (e: Exception) {
        Log.w(TAG, "Couldn't read the code table", e)
        emptyMap()
    }

    fun history(context: Context): List<ObdReading> = try {
        File(context.filesDir, HISTORY_FILE).takeIf { it.exists() }?.readText().let(ObdHistory::decode)
    } catch (e: IOException) {
        emptyList()
    }

    fun addReading(context: Context, reading: ObdReading): List<ObdReading> {
        val updated = ObdHistory.add(history(context), reading)
        try {
            File(context.filesDir, HISTORY_FILE).writeText(ObdHistory.encode(updated))
        } catch (e: IOException) {
            Log.w(TAG, "Couldn't save the reading", e)
        }
        return updated
    }

    /**
     * Connects to the paired adapter at [address], reads the codes and hangs up. Slow (several
     * seconds), so it runs off the main thread. Throws [ObdException] or [IOException].
     */
    @SuppressLint("MissingPermission")
    suspend fun read(context: Context, address: String): ObdReport = withContext(Dispatchers.IO) {
        if (!Permissions.hasBluetooth(context)) throw IOException("Bluetooth isn't allowed")
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: throw IOException("No Bluetooth on this phone")
        val device = adapter.getRemoteDevice(address)
        // Classic Bluetooth serial port, which is what ELM327 adapters speak.
        val socket: BluetoothSocket = try {
            device.createRfcommSocketToServiceRecord(SERIAL_PORT).also { it.connect() }
        } catch (first: IOException) {
            // Many clone adapters only accept the unauthenticated kind of connection.
            device.createInsecureRfcommSocketToServiceRecord(SERIAL_PORT).also { it.connect() }
        }
        socket.use { ObdReader(BluetoothObdLink(it)).read() }
    }

    private val SERIAL_PORT: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
}

/** [ObdLink] over a Bluetooth serial socket: writes the command and a return, reads up to the ">" prompt. */
class BluetoothObdLink(socket: BluetoothSocket) : ObdLink {
    private val input = socket.inputStream
    private val output = socket.outputStream

    override fun send(command: String): String {
        output.write((command + "\r").toByteArray(Charsets.US_ASCII))
        output.flush()
        val reply = StringBuilder()
        // A reset or a first "SEARCHING..." can take a few seconds; give up after a while rather than hang.
        val deadline = System.currentTimeMillis() + if (command == "ATZ" || !command.startsWith("AT")) SLOW_MS else FAST_MS
        while (System.currentTimeMillis() < deadline) {
            if (input.available() == 0) {
                Thread.sleep(20)
                continue
            }
            val byte = input.read()
            if (byte < 0 || byte == '>'.code) return reply.toString()
            reply.append(byte.toChar())
        }
        return reply.toString()
    }

    private companion object {
        const val SLOW_MS = 12_000L
        const val FAST_MS = 3_000L
    }
}
