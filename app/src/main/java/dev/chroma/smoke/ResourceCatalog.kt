package dev.chroma.smoke

import androidx.annotation.StringRes

enum class ResourceCategory { TEMPLATE, GRID, FRAME, STICKER }
data class ResourceSlot(val page:Int,val x:Float,val y:Float,val width:Float,val height:Float,val order:Int,val source:String,val frame:Frame?=null)
data class CreativeResource(val id:String,val revision:Int,@param:StringRes val title:Int,val category:ResourceCategory,
    val formats:Set<Format>,val pages:Int,val slots:List<ResourceSlot>,val requiredSources:Int,
    val decoration:String,val origin:String,val preset:Preset?=null,val collection:String?=null)

/** Definitions only. Images are supplied by the user when resources are applied. */
object ResourceCatalog {
    private val formats = Format.values().toSet()
    private fun slot(x:Float,y:Float,w:Float,h:Float,n:Int) = ResourceSlot(0,x,y,w,h,n,"photo.$n")
    private fun resource(id:String,@StringRes title:Int,category:ResourceCategory,slots:List<ResourceSlot>,decoration:String="") =
        CreativeResource(id,1,title,category,formats,1,slots,slots.size,decoration,"CHROMA")
    val entries:List<CreativeResource> = Preset.values().map {
        CreativeResource("preset.${it.name.lowercase()}.v1",1,it.title,ResourceCategory.TEMPLATE,formats,it.pages,
            emptyList(),it.slots,"", "CHROMA",it)
    } + listOf(
        resource("grid.diptych.v1",R.string.grid_two,ResourceCategory.GRID,listOf(slot(.04f,.04f,.44f,.92f,0),slot(.52f,.04f,.44f,.92f,1))),
        resource("grid.one-two.v1",R.string.grid_one_two,ResourceCategory.GRID,listOf(slot(.04f,.04f,.92f,.44f,0),slot(.04f,.52f,.44f,.44f,1),slot(.52f,.52f,.44f,.44f,2))),
        resource("grid.two-two.v1",R.string.grid_four,ResourceCategory.GRID,(0..3).map { slot(.04f+(it%2)*.48f,.04f+(it/2)*.48f,.44f,.44f,it) }),
        resource("grid.three-three.v1",R.string.grid_nine,ResourceCategory.GRID,(0..8).map { slot(.02f+(it%3)*.33f,.02f+(it/3)*.33f,.30f,.30f,it) }),
        resource("roll.vertical.v1",R.string.film_roll,ResourceCategory.FRAME,(0..2).map { slot(.12f,.08f+it*.29f,.76f,.26f,it) },"film")
    ) + WinterCollection.entries
}
