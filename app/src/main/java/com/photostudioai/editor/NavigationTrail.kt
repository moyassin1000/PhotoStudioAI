package com.photostudioai.editor
object NavigationTrail {
    fun push(trail:MutableList<String>,from:String,to:String){
        if(from==to)return
        if(trail.size>=40)trail.removeAt(0)
        trail.add(from)
    }
    fun pop(trail:MutableList<String>):String?=if(trail.isEmpty())null else trail.removeAt(trail.lastIndex)
}
