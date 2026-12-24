// SPDX-License-Identifier: GPL-3.0-only
package com.inkorithm53.privategallery

import android.Manifest
import android.app.Activity
import android.app.RecoverableSecurityException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.AnimatedImageDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.WindowManager
import android.widget.ImageView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.DateFormat
import java.util.Date

class MainActivity : FragmentActivity() {
    private var model:GalleryModel?=null
    private var incoming by mutableStateOf<Uri?>(null)
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        incoming=intent?.data?.takeIf{intent.action==Intent.ACTION_VIEW}
        setContent {
            val vm:GalleryModel=viewModel(); model=vm
            val dark=when(vm.theme){"Dark"->true;"Light"->false;else->isSystemInDarkTheme()}
            MaterialTheme(colorScheme=if(dark) darkColorScheme(primary=Color(0xFFA7DBCA),secondary=Color(0xFFB8C9B9),surface=Color(0xFF141C19)) else lightColorScheme(primary=Color(0xFF286454),secondary=Color(0xFF53695F),background=Color(0xFFF8FBF7),surface=Color(0xFFF8FBF7))) {
                Surface(Modifier.fillMaxSize()) {
                    GalleryScreen(vm,incoming,{incoming=null},::biometric)
                    if(vm.locked) LockScreen(vm,::biometric)
                }
            }
        }
    }
    override fun onNewIntent(intent:Intent) { super.onNewIntent(intent); setIntent(intent); incoming=intent.data }
    override fun onResume(){super.onResume();model?.reload()}
    override fun onStop(){super.onStop();if(!isChangingConfigurations && model?.privacy?.hasPin==true){model?.locked=true;Images.clear()}}
    private fun biometric(onSuccess:()->Unit,onError:(String)->Unit) {
        if(BiometricManager.from(this).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)!=BiometricManager.BIOMETRIC_SUCCESS){onError("Strong biometrics are unavailable.");return}
        BiometricPrompt(this,androidx.core.content.ContextCompat.getMainExecutor(this),object:BiometricPrompt.AuthenticationCallback(){
            override fun onAuthenticationSucceeded(result:BiometricPrompt.AuthenticationResult){onSuccess()}
            override fun onAuthenticationError(errorCode:Int,errString:CharSequence){onError(errString.toString())}
        }).authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("Unlock private gallery").setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG).setNegativeButtonText("Use PIN").build())
    }
}

@Composable private fun LockScreen(vm:GalleryModel, biometric: (()->Unit,(String)->Unit)->Unit) {
    var pin by remember{mutableStateOf("")};var message by remember{mutableStateOf("")}
    var failures by remember{mutableIntStateOf(0)};var wait by remember{mutableStateOf(false)}
    val scope=rememberCoroutineScope()
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(28.dp),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally) {
        Icon(Icons.Default.Lock,null,Modifier.size(52.dp),tint=MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(20.dp));Text("Gallery locked",style=MaterialTheme.typography.headlineMedium)
        Text("Enter the PIN stored on this device.")
        Spacer(Modifier.height(20.dp))
        OutlinedTextField(pin,{if(it.length<=12 && it.all { c -> c in '0'..'9' })pin=it},label={Text("PIN")},singleLine=true,visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.NumberPassword))
        Text(message,color=MaterialTheme.colorScheme.error)
        Button(enabled=!wait && pin.length>=6,onClick={
            val attempt=pin;pin="";scope.launch{
                wait=true
                if(withContext(Dispatchers.Default){vm.privacy.verify(attempt)}){vm.locked=false;message=""}
                else {failures++;message="Incorrect PIN";delay(if(failures>=5)30000 else 500);wait=false}
            }
        }){Text("Unlock")}
        if(vm.bioEnabled) TextButton(onClick={biometric({vm.locked=false},{message=it})}){Text("Use biometrics")}
    }
}

private fun permissions():Array<String> = when {
    Build.VERSION.SDK_INT>=34 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES,Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
    Build.VERSION.SDK_INT>=33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
    Build.VERSION.SDK_INT<=28 -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE,Manifest.permission.WRITE_EXTERNAL_STORAGE)
    else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
}
private fun hasMedia(context:android.content.Context):Boolean = permissions().filter{it!=Manifest.permission.WRITE_EXTERNAL_STORAGE}.any {context.checkSelfPermission(it)==PackageManager.PERMISSION_GRANTED}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun GalleryScreen(vm:GalleryModel,incoming:Uri?,consumeIncoming:()->Unit,biometric:(()->Unit,(String)->Unit)->Unit) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val snack=remember{SnackbarHostState()}
    var tab by remember{mutableStateOf("Photos")}
    var album by remember{mutableStateOf<String?>(null)}
    var query by remember{mutableStateOf("")}
    var sort by remember{mutableStateOf(Sort.NEWEST)}
    var showHidden by remember{mutableStateOf(false)}
    var selected by remember{mutableStateOf<Photo?>(null)}
    var openMenu by remember{mutableStateOf(false)}
    var access by remember{mutableStateOf(hasMedia(context))}
    var pending by remember{mutableStateOf<(() -> Unit)?>(null)}
    var operation by remember{mutableStateOf<Pair<Photo,Boolean>?>(null)}
    var writeConsent by remember{mutableStateOf(false)}
    var rename by remember{mutableStateOf<Photo?>(null)}
    var delete by remember{mutableStateOf<Photo?>(null)}
    var edit by remember{mutableStateOf<Photo?>(null)}
    var exportBitmap by remember{mutableStateOf<Bitmap?>(null)}
    var details by remember{mutableStateOf<Photo?>(null)}
    fun message(s:String){scope.launch{snack.showSnackbar(s)}}
    val consent=rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()){result->
        val action=pending;pending=null
        if(result.resultCode==Activity.RESULT_OK){action?.invoke();vm.reload()}else message("Operation cancelled.")
        writeConsent=false
    }
    fun mutate(p:Photo,isDelete:Boolean,work:()->Unit){
        scope.launch{
            try{
                withContext(Dispatchers.IO){work()}
                selected=null;Images.clear();vm.reload();message(if(isDelete)"Image deleted." else "Image renamed.")
            }catch(e:SecurityException){
                try {
                    if(!p.document && Build.VERSION.SDK_INT>=30 && !writeConsent){
                        val request=if(isDelete)MediaStore.createDeleteRequest(context.contentResolver,listOf(p.uri)) else MediaStore.createWriteRequest(context.contentResolver,listOf(p.uri))
                        writeConsent=true
                        pending=if(isDelete) { { selected=null;Images.clear() } } else { { scope.launch { try { withContext(Dispatchers.IO){work()}; selected=null;Images.clear();vm.reload();message("Image renamed.") }catch(ex:Exception){message(ex.message ?: "Rename failed.")} } } }
                        consent.launch(IntentSenderRequest.Builder(request.intentSender).build())
                    } else if(Build.VERSION.SDK_INT>=29 && e is RecoverableSecurityException && !writeConsent){
                        writeConsent=true
                        pending={scope.launch{try{withContext(Dispatchers.IO){work()};selected=null;Images.clear();vm.reload()}catch(ex:Exception){message(ex.message ?: "Operation failed.")}}}
                        consent.launch(IntentSenderRequest.Builder(e.userAction.actionIntent.intentSender).build())
                    }else message("This file cannot be changed with the current access.")
                }catch(ex:Exception){writeConsent=false;message(ex.message ?: "Permission request failed.")}
            }catch(e:Exception){message(e.message ?: "Operation failed.")}
        }
    }
    val permissionLauncher=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()){access=hasMedia(context);vm.reload()}
    val addFolder=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()){uri->
        if(uri!=null) try{vm.storage.addTree(uri);vm.reload()}catch(e:Exception){message(e.message ?: "Folder not available.")}
    }
    val destination=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()){uri->
        val request=operation;operation=null
        if(uri!=null && request!=null) scope.launch {
            try{
                withContext(Dispatchers.IO){vm.storage.copy(request.first,uri)}
                vm.reload()
                if(request.second){delete=request.first;message("Copy complete. Confirm deletion of the original to finish moving.")}
                else message("Copy saved.")
            }catch(e:Exception){message(e.message ?: "Copy failed.")}
        }
    }
    val saveEdited=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")){uri->
        val b=exportBitmap;exportBitmap=null
        if(uri!=null && b!=null) scope.launch{
            try{
                require(Formats.local(uri)){"Choose a local storage location."}
                withContext(Dispatchers.IO){checkNotNull(context.contentResolver.openOutputStream(uri,"w")).use{check(b.compress(Bitmap.CompressFormat.PNG,100,it))}}
                edit=null;vm.reload();message("PNG copy saved.")
            }catch(e:Exception){message(e.message ?: "Export failed.")}
        }
    }
    fun share(p:Photo,sanitized:Boolean){
        scope.launch{
            try{
                val uri=if(sanitized) withContext(Dispatchers.IO){
                    val b=checkNotNull(Images.decode(context,p,4096)){"Unable to decode image."}
                    val dir=File(context.cacheDir,"shared").apply{mkdirs()}
                    dir.listFiles()?.filter{System.currentTimeMillis()-it.lastModified()>86400000}?.forEach{it.delete()}
                    val file=File.createTempFile("image_",".png",dir)
                    file.outputStream().use{check(b.compress(Bitmap.CompressFormat.PNG,100,it))}
                    FileProvider.getUriForFile(context,context.packageName+".share",file)
                }else p.uri
                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply{type=if(sanitized)"image/png" else p.mime;putExtra(Intent.EXTRA_STREAM,uri);clipData=android.content.ClipData.newRawUri("Image",uri);addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)},"Share image"))
            }catch(e:Exception){message(e.message ?: "Sharing failed.")}
        }
    }
    LaunchedEffect(Unit){vm.reload()}
    LaunchedEffect(incoming){if(incoming!=null){selected=withContext(Dispatchers.IO){vm.storage.fromUri(incoming)};if(selected==null)message("Only readable local images can be opened.");consumeIncoming()}}
    LaunchedEffect(vm.error){vm.error?.let{message(it);vm.error=null}}
    if(vm.locked) return
    val visible=sortedPhotos(vm.photos.filter{(showHidden || !vm.hidden(it.album)) && (album==null || it.album==album) && (tab!="Favorites" || vm.favorite(it)) && (query.isBlank() || it.name.contains(query,true))},sort)
    BackHandler(selected!=null || album!=null || edit!=null){ when{edit!=null->edit=null;selected!=null->selected=null;else->album=null} }
    Scaffold(snackbarHost={SnackbarHost(snack)},topBar={
        if(selected==null && edit==null) TopAppBar(title={Column{Text(album ?: if(tab=="Photos")"Private Gallery" else tab);if(tab=="Photos")Text("On this device",style=MaterialTheme.typography.labelMedium)}},navigationIcon={if(album!=null)IconButton({album=null}){Icon(Icons.Default.ArrowBack,"Back")}},actions={
            IconButton({vm.reload()}){Icon(Icons.Default.Refresh,"Refresh")}
            Box{IconButton({openMenu=true}){Icon(Icons.Default.MoreVert,"Options")};DropdownMenu(openMenu,{openMenu=false}){
                Sort.entries.forEach{item->DropdownMenuItem(text={Text("Sort: "+item.name.lowercase().replaceFirstChar{it.uppercase()})},onClick={sort=item;openMenu=false})}
                DropdownMenuItem(text={Text("Add local folder")},onClick={openMenu=false;addFolder.launch(null)})
            }}
        })
    },bottomBar={
        if(selected==null && edit==null) NavigationBar {
            listOf("Photos" to Icons.Default.PhotoLibrary,"Albums" to Icons.Default.Folder,"Favorites" to Icons.Default.Favorite,"Settings" to Icons.Default.Settings).forEach{(name,icon)->
                NavigationBarItem(selected=tab==name,onClick={tab=name;album=null;query=""},icon={Icon(icon,name)},label={Text(name)})
            }
        }
    }){padding->
        Box(Modifier.fillMaxSize().padding(padding)){
            val editing=edit;val current=selected
            when {
                editing!=null -> Editor(editing,{edit=null}) { b->exportBitmap=b;saveEdited.launch(editing.name.substringBeforeLast('.')+"_edited.png") }
                current!=null -> Viewer(current,visible,vm,{selected=it},{selected=null},{details=current},{rename=current},{delete=current},{edit=current},{move->operation=current to move;destination.launch(null)},{clean->share(current,clean)})
                tab=="Settings" -> Settings(vm,showHidden,{showHidden=it},{addFolder.launch(null)},biometric,::message)
                else -> Column(Modifier.fillMaxSize()){
                    if(!access) {
                        Card(Modifier.padding(12.dp).fillMaxWidth()){
                            Column(Modifier.padding(16.dp)){Text("Choose how to access your photos",style=MaterialTheme.typography.titleMedium);Text("Allow media access or select local folders. No network access is requested.");Row{Button({permissionLauncher.launch(permissions())}){Text("Allow photos")};TextButton({addFolder.launch(null)}){Text("Pick folder")}}}
                        }
                    }
                    if(Build.VERSION.SDK_INT>=34 && access) TextButton({permissionLauncher.launch(permissions())},Modifier.align(Alignment.End)){Text("Manage photo access")}
                    OutlinedTextField(query,{query=it},Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=6.dp),singleLine=true,leadingIcon={Icon(Icons.Default.Search,null)},placeholder={Text("Search images")})
                    Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically){Text("${visible.size} images",style=MaterialTheme.typography.labelLarge);Spacer(Modifier.weight(1f));if(vm.loading)CircularProgressIndicator(Modifier.size(20.dp),strokeWidth=2.dp)}
                    if(visible.isEmpty() && !vm.loading) Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){Column(horizontalAlignment=Alignment.CenterHorizontally){Icon(Icons.Default.PhotoLibrary,null,Modifier.size(48.dp));Text("No images to display");TextButton({addFolder.launch(null)}){Text("Add local folder")}}}
                    else if(tab=="Albums" && album==null) {
                        val groups=visible.groupBy{it.album}.entries.sortedBy{it.key.lowercase()}
                        LazyVerticalGrid(GridCells.Fixed(2),contentPadding=PaddingValues(12.dp),horizontalArrangement=Arrangement.spacedBy(12.dp),verticalArrangement=Arrangement.spacedBy(16.dp)){
                            items(groups,key={it.key}){group->Column(Modifier.clickable{album=group.key}){
                                Thumb(group.value.first(),Modifier.fillMaxWidth().aspectRatio(1.3f).clip(RoundedCornerShape(14.dp)))
                                Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text(group.key,maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.titleMedium);Text("${group.value.size} images",style=MaterialTheme.typography.labelMedium)}
                                    IconButton({vm.flag("hidden:${group.key}","hidden")}){Icon(if(vm.hidden(group.key))Icons.Default.VisibilityOff else Icons.Default.Visibility,"Toggle hidden album")}}
                            }}
                        }
                    }else LazyVerticalGrid(GridCells.Fixed(vm.columns),contentPadding=PaddingValues(8.dp),horizontalArrangement=Arrangement.spacedBy(4.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                        items(visible,key={it.key}){p->Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape(7.dp)).clickable{selected=p}){Thumb(p,Modifier.fillMaxSize());if(vm.favorite(p))Icon(Icons.Default.Favorite,"Favorite",Modifier.align(Alignment.TopEnd).padding(5.dp).size(16.dp),tint=Color.White)}}
                    }
                }
            }
        }
    }
    rename?.let{p->var name by remember(p){mutableStateOf(p.name)};AlertDialog(onDismissRequest={rename=null},title={Text("Rename image")},text={OutlinedTextField(name,{name=it},singleLine=true)},confirmButton={TextButton({rename=null;mutate(p,false){vm.storage.rename(p,name)}}){Text("Rename")}},dismissButton={TextButton({rename=null}){Text("Cancel")}})}
    delete?.let{p->AlertDialog(onDismissRequest={delete=null},title={Text("Delete original?")},text={Text("This permanently deletes ${p.name} from its storage location if permission is granted.")},confirmButton={TextButton({delete=null;mutate(p,true){vm.storage.delete(p)}}){Text("Delete")}},dismissButton={TextButton({delete=null}){Text("Cancel")}})}
    details?.let{p->val data by produceState<List<Pair<String,String>>>(emptyList(),p){value=withContext(Dispatchers.IO){Images.metadata(context,p)}};AlertDialog(onDismissRequest={details=null},title={Text("Image details")},text={Column(Modifier.verticalScroll(rememberScrollState())){data.forEach{(k,v)->Text(k,style=MaterialTheme.typography.labelMedium);Text(v);Spacer(Modifier.height(9.dp))}}},confirmButton={TextButton({details=null}){Text("Close")}})}
}

@Composable private fun Thumb(p:Photo,modifier:Modifier=Modifier) {
    val ctx=LocalContext.current
    val bitmap by produceState<Bitmap?>(null,p.key,p.date,p.size){value=withContext(Dispatchers.IO){Images.thumbnail(ctx,p)}}
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant),contentAlignment=Alignment.Center){
        bitmap?.let{Image(it.asImageBitmap(),p.name,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)}
            ?: Column(horizontalAlignment=Alignment.CenterHorizontally){Icon(Icons.Default.Image,null);Text(p.extension.uppercase().ifBlank{"IMAGE"},style=MaterialTheme.typography.labelSmall,maxLines=1)}
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun Viewer(p:Photo,photos:List<Photo>,vm:GalleryModel,onSelect:(Photo)->Unit,onClose:()->Unit,onInfo:()->Unit,onRename:()->Unit,onDelete:()->Unit,onEdit:()->Unit,onCopy:(Boolean)->Unit,onShare:(Boolean)->Unit) {
    val ctx=LocalContext.current
    var menu by remember{mutableStateOf(false)}
    var slideshow by remember{mutableStateOf(false)}
    var animate by remember(p.key){mutableStateOf(false)}
    var full by remember{mutableStateOf(false)}
    var zoom by remember(p.key){mutableFloatStateOf(1f)}
    var pan by remember(p.key){mutableStateOf(Offset.Zero)}
    val index=photos.indexOfFirst{it.key==p.key}
    var loaded by remember(p.key){mutableStateOf(false)}
    val bitmap by produceState<Bitmap?>(null,p.key,p.date){
        value=withContext(Dispatchers.IO){Images.decode(ctx,p,4096)}
        loaded=true
    }
    val animated by produceState<android.graphics.drawable.Drawable?>(null,p.key,animate){
        value=if(animate) withContext(Dispatchers.IO){Images.animation(ctx,p)} else null
    }
    LaunchedEffect(slideshow,p.key){if(slideshow && photos.size>1){delay(3500);onSelect(photos[(index+1).mod(photos.size)])}}
    Column(Modifier.fillMaxSize().background(Color(0xFF101411))){
        if(!full) Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal=4.dp),verticalAlignment=Alignment.CenterVertically){
            IconButton(onClose){Icon(Icons.Default.ArrowBack,"Back")}
            Column(Modifier.weight(1f)){Text(p.name,maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.titleMedium);Text(if(index>=0)"${index+1} of ${photos.size}" else p.album,style=MaterialTheme.typography.labelSmall)}
            IconButton({vm.flag("favorite:${p.key}","favorite")}){Icon(if(vm.favorite(p))Icons.Default.Favorite else Icons.Default.FavoriteBorder,"Favorite")}
            Box{
                IconButton({menu=true}){Icon(Icons.Default.MoreVert,"Image options")}
                DropdownMenu(menu,{menu=false}){
                    listOf("Details" to onInfo,"Rename" to onRename,"Copy to folder" to {onCopy(false)},"Move to folder" to {onCopy(true)},"Edit a copy" to onEdit,"Share original" to {onShare(false)},"Share without metadata" to {onShare(true)},"Delete" to onDelete).forEach{(label,action)->DropdownMenuItem(text={Text(label)},onClick={menu=false;action()})}
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(0.dp)),contentAlignment=Alignment.Center){
            val drawable=animated
            if(drawable!=null && Build.VERSION.SDK_INT>=28){
                AndroidView(factory={c->ImageView(c).apply{scaleType=ImageView.ScaleType.FIT_CENTER}},update={view->view.setImageDrawable(drawable);(drawable as? AnimatedImageDrawable)?.start()},modifier=Modifier.fillMaxSize())
                DisposableEffect(drawable){onDispose{(drawable as? AnimatedImageDrawable)?.stop()}}
            }else {
                val b=bitmap
                if(b!=null) Image(b.asImageBitmap(),p.name,Modifier.fillMaxSize().pointerInput(p.key){detectTransformGestures{_,delta,scale,_->zoom=(zoom*scale).coerceIn(1f,8f);pan=if(zoom==1f)Offset.Zero else pan+delta}}.graphicsLayer{scaleX=zoom;scaleY=zoom;translationX=pan.x;translationY=pan.y},contentScale=ContentScale.Fit)
                else if(!loaded) CircularProgressIndicator(color=Color.White)
                else Text("Preview unavailable for this file.",color=Color.White,modifier=Modifier.padding(24.dp))
                if(animate && drawable==null && loaded) Text("Animation unavailable or still image",color=Color.White,modifier=Modifier.align(Alignment.BottomCenter).padding(12.dp))
            }
            if(full) IconButton({full=false},Modifier.align(Alignment.TopEnd)){Icon(Icons.Default.FullscreenExit,"Exit full screen",tint=Color.White)}
        }
        if(!full) Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface),horizontalArrangement=Arrangement.SpaceEvenly,verticalAlignment=Alignment.CenterVertically){
            IconButton({if(index>0)onSelect(photos[index-1])},enabled=index>0){Icon(Icons.Default.ChevronLeft,"Previous")}
            IconButton({zoom=1f;pan=Offset.Zero}){Icon(Icons.Default.ZoomOutMap,"Reset zoom")}
            IconButton({full=true}){Icon(Icons.Default.Fullscreen,"Full screen")}
            if(p.extension in setOf("gif","webp","png","apng"))IconButton({animate=!animate}){Icon(if(animate)Icons.Default.Pause else Icons.Default.PlayArrow,"Toggle animation")}
            IconButton({slideshow=!slideshow},enabled=photos.size>1){Icon(if(slideshow)Icons.Default.PauseCircle else Icons.Default.Slideshow,"Slideshow")}
            IconButton({if(index>=0 && index<photos.lastIndex)onSelect(photos[index+1])},enabled=index>=0 && index<photos.lastIndex){Icon(Icons.Default.ChevronRight,"Next")}
        }
    }
}

@Composable private fun Editor(p:Photo,onClose:()->Unit,onSave:(Bitmap)->Unit) {
    val ctx=LocalContext.current
    val source by produceState<Bitmap?>(null,p.key){value=withContext(Dispatchers.IO){Images.decode(ctx,p,4096)}}
    var rotate by remember{mutableIntStateOf(0)};var flip by remember{mutableStateOf(false)};var crop by remember{mutableStateOf(false)}
    val preview by produceState<Bitmap?>(null,source,rotate,flip,crop){value=source?.let{withContext(Dispatchers.Default){Images.transform(it,rotate,flip,crop)}}}
    Column(Modifier.fillMaxSize().padding(12.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){IconButton(onClose){Icon(Icons.Default.Close,"Close editor")};Text("Edit copy",style=MaterialTheme.typography.headlineSmall,modifier=Modifier.weight(1f));Button({preview?.let(onSave)},enabled=preview!=null){Text("Save PNG")}}
        Box(Modifier.weight(1f).fillMaxWidth().background(Color(0xFF141A17)),contentAlignment=Alignment.Center){preview?.let{Image(it.asImageBitmap(),"Edited preview",Modifier.fillMaxSize(),contentScale=ContentScale.Fit)}?:Text("Loading or unavailable",color=Color.White)}
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){TextButton({rotate=(rotate+90)%360}){Text("Rotate")};TextButton({flip=!flip}){Text("Flip")};FilterChip(selected=crop,onClick={crop=!crop},label={Text("Square crop")});TextButton({rotate=0;flip=false;crop=false}){Text("Reset")}}
        Text("Creates a separate PNG, up to 4096 px, without original EXIF metadata. The original is unchanged.",style=MaterialTheme.typography.bodySmall)
    }
}

@Composable private fun Settings(vm:GalleryModel,showHidden:Boolean,setHidden:(Boolean)->Unit,addFolder:()->Unit,biometric:(()->Unit,(String)->Unit)->Unit,message:(String)->Unit) {
    var pinDialog by remember{mutableStateOf(false)}
    var disableDialog by remember{mutableStateOf(false)}
    var folderList by remember{mutableStateOf(vm.storage.trees())}
    val scope=rememberCoroutineScope()
    val ctx=LocalContext.current
    LaunchedEffect(vm.loading){folderList=vm.storage.trees()}
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
        item{Text("Appearance",style=MaterialTheme.typography.titleLarge)}
        item{Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf("System","Light","Dark").forEach{theme->FilterChip(selected=vm.theme==theme,onClick={vm.updateTheme(theme)},label={Text(theme)})}}}
        item{Text("Grid columns: ${vm.columns}");Slider(vm.columns.toFloat(),{vm.updateColumns(it.toInt())},valueRange=2f..6f,steps=3)}
        item{HorizontalDivider();Text("Privacy",style=MaterialTheme.typography.titleLarge)}
        item{Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text("Reveal hidden albums");Text("Hides albums inside this app only.",style=MaterialTheme.typography.bodySmall)};Switch(showHidden,setHidden)}}
        item{Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text("App PIN");Text("Locks the interface when you leave the app.",style=MaterialTheme.typography.bodySmall)};Switch(vm.pinEnabled,{if(it)pinDialog=true else disableDialog=true})}}
        item{Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text("Biometric unlock");Text("Requires a PIN and strong enrolled biometrics.",style=MaterialTheme.typography.bodySmall)};Switch(vm.bioEnabled,{enabled->if(enabled){biometric({vm.privacy.enableBiometric(true);vm.pinChanged()},{message(it)})}else{vm.privacy.enableBiometric(false);vm.pinChanged()}},enabled=vm.pinEnabled)}}
        item{OutlinedButton({Images.clear();scope.launch{withContext(Dispatchers.IO){File(ctx.cacheDir,"shared").deleteRecursively()};message("Preview cache and temporary share copies cleared.")}}){Text("Clear temporary copies")}}
        item{HorizontalDivider();Text("Local folders",style=MaterialTheme.typography.titleLarge);Text("Select folders on internal storage or an SD card to discover additional formats.")}
        item{Button(addFolder){Text("Add local folder")}}
        items(folderList,key={it.toString()}){uri->Row(verticalAlignment=Alignment.CenterVertically){Text(uri.lastPathSegment ?: "Folder",Modifier.weight(1f),maxLines=2,overflow=TextOverflow.Ellipsis);TextButton({runCatching{vm.storage.forgetTree(uri)}.onSuccess{folderList=vm.storage.trees();vm.reload()}.onFailure{message(it.message ?: "Could not remove access.")}}){Text("Remove access")}}}
        item{HorizontalDivider();Text("About",style=MaterialTheme.typography.titleLarge);Text("Simple Private Gallery 1.0.0");Text("Developer: Sourabh Singh");Text("GPL-3.0-only");Spacer(Modifier.height(8.dp));Text("No internet permission, advertising, accounts or analytics. Your original pictures remain in their storage locations. An app PIN is not an encrypted photo vault. Android stores granted folder permissions. Sharing hands files to the selected app.")}
    }
    if(pinDialog || disableDialog){
        var pin by remember{mutableStateOf("")};var confirm by remember{mutableStateOf("")};var error by remember{mutableStateOf("")};var busy by remember{mutableStateOf(false)}
        AlertDialog(onDismissRequest={if(!busy){pinDialog=false;disableDialog=false}},title={Text(if(disableDialog)"Disable app PIN" else "Set app PIN")},text={Column{
            OutlinedTextField(pin,{if(it.length<=12 && it.all { c -> c in '0'..'9' })pin=it},label={Text(if(disableDialog)"Current PIN" else "6–12 digit PIN")},singleLine=true,visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.NumberPassword))
            if(!disableDialog)OutlinedTextField(confirm,{if(it.length<=12 && it.all { c -> c in '0'..'9' })confirm=it},label={Text("Confirm PIN")},singleLine=true,visualTransformation=PasswordVisualTransformation(),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.NumberPassword))
            Text(error,color=MaterialTheme.colorScheme.error)
        }},confirmButton={TextButton(enabled=!busy,onClick={
            if(pin.length !in 6..12 || (!disableDialog && pin!=confirm)){error="Check PIN length and confirmation.";return@TextButton}
            busy=true;scope.launch{
                val ok=withContext(Dispatchers.Default){if(disableDialog){if(vm.privacy.verify(pin)){vm.privacy.disable();true}else false}else{vm.privacy.setPin(pin);true}}
                busy=false
                if(ok){vm.pinChanged();pinDialog=false;disableDialog=false;message("Privacy settings updated.")}else error="Incorrect PIN."
            }
        }){Text("Confirm")}},dismissButton={TextButton({pinDialog=false;disableDialog=false},enabled=!busy){Text("Cancel")}})
    }
}
