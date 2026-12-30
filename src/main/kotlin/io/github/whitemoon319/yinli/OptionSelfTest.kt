package io.github.whitemoon319.yinli

import org.json.JSONArray
import org.json.JSONObject

/** Pure checks for option-value equality used by the lightweight refresh paths. */
internal object OptionSelfTest {
    fun run():String {
        val fails=ArrayList<String>()
        fun check(name:String, ok:Boolean) { if (!ok) fails.add(name) }
        val nested=JSONObject().put("items",JSONArray().put(1).put(JSONObject().put("x","a")))
        check("array.eq",sameOption(nested,JSONObject(nested.toString())))
        check("array.ne",!sameOption(nested,JSONObject().put("items",JSONArray().put(1).put(JSONObject().put("x","b")))))
        check("object.order",sameOption(JSONObject("{\"a\":1,\"b\":2}"),JSONObject("{\"b\":2,\"a\":1}")))
        check("number.intLong",sameOption(1,1L))
        check("number.largeLong",!sameOption(9007199254740992L,9007199254740993L))
        check("null.jsonNull",sameOption(null,JSONObject.NULL))
        check("bool.type",!sameOption(false,"false"))
        return fails.joinToString("; ")
    }
}
