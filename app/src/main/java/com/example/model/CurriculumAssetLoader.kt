package com.example.model

import android.content.Context
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

/**
 * Loads structured curriculum assets (e.g. x86_registers.json) using Moshi,
 * falling back to in-memory defaults if an asset cannot be read.
 */
object CurriculumAssetLoader {

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val registerListAdapter by lazy {
        val type = Types.newParameterizedType(List::class.java, X86RegisterInfo::class.java)
        moshi.adapter<List<X86RegisterInfo>>(type)
    }

    fun parseRegistersJson(json: String): List<X86RegisterInfo> {
        return registerListAdapter.fromJson(json) ?: emptyList()
    }

    fun loadX86Registers(context: Context): List<X86RegisterInfo> {
        return try {
            val json = context.assets.open("x86_registers.json").bufferedReader().use { it.readText() }
            parseRegistersJson(json).ifEmpty { X86CurriculumRepository.REGISTER_CATALOG }
        } catch (_: Exception) {
            X86CurriculumRepository.REGISTER_CATALOG
        }
    }
}
