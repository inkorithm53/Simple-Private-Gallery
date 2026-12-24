// SPDX-License-Identifier: GPL-3.0-only
package com.inkorithm53.privategallery

import android.app.Application
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class GalleryModel(app:Application):AndroidViewModel(app) {
    val storage=Storage(app)
    val privacy=Privacy(app)
    private val db=Room.databaseBuilder(app,GalleryDb::class.java,"gallery.db").build()
    var photos by mutableStateOf(emptyList<Photo>()); private set
    var flags by mutableStateOf(emptyList<Flag>()); private set
    var loading by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null)
    var locked by mutableStateOf(privacy.hasPin)
    var theme by mutableStateOf(privacy.prefs.getString("theme","System") ?: "System")
    var columns by mutableIntStateOf(privacy.prefs.getInt("columns",3).coerceIn(2,6))
    var pinEnabled by mutableStateOf(privacy.hasPin)
    var bioEnabled by mutableStateOf(privacy.biometric)
    private var scanJob:Job?=null
    fun reload() {
        scanJob?.cancel()
        scanJob=viewModelScope.launch {
            loading=true
            try { photos=storage.scan(); flags=db.flags().all() }
            catch(e:kotlinx.coroutines.CancellationException){ throw e }
            catch(e:Exception){error=e.message ?: "Unable to scan."}
            finally { loading=false }
        }
    }
    fun favorite(p:Photo)=flags.any{it.id=="favorite:${p.key}"}
    fun hidden(album:String)=flags.any{it.id=="hidden:$album"}
    fun flag(id:String,kind:String) {
        viewModelScope.launch {
            if(flags.any{it.id==id}) db.flags().remove(id) else db.flags().put(Flag(id,kind))
            flags=db.flags().all()
        }
    }
    fun updateTheme(value:String){ theme=value;privacy.prefs.edit().putString("theme",value).apply() }
    fun updateColumns(value:Int){columns=value;privacy.prefs.edit().putInt("columns",value).apply()}
    fun pinChanged(){pinEnabled=privacy.hasPin;bioEnabled=privacy.biometric}
    override fun onCleared(){db.close();super.onCleared()}
}
