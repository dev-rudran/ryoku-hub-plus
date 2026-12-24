package dev.ryoku.hub.system

import dev.ryoku.hub.ui.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class SystemLoadTest {
    @Test fun readsTheHelpersReply() {
        val load = JSONObject("""{"host":"ryoku","os":"Linux","kernel":"7","processor":"i5","cpu":12.5,"cores":[1.0,24],
            "temperature":null,"memory":{"used":4,"total":8,"swapUsed":0,"swapTotal":0},"network":{"down":1,"up":2},
            "disk":{"read":0,"write":0},"gpu":{"name":"NVIDIA","asleep":true},"battery":80,"uptime":60,"threads":9,"count":2,
            "groups":[{"key":"app:Zen","name":"Zen","kind":"apps","cpu":3.0,"memory":7,"guard":"","count":1,
              "members":[{"pid":5,"start":99,"name":"zen","cpu":3.0,"memory":7,"guard":""}]}]}""").systemLoad()
        assertNull(load.temperature)
        assertEquals(50f, load.memory)
        assertTrue(load.gpu!!.asleep)
        assertNull(load.gpu!!.usage)
        assertEquals(SystemKind.Apps, load.groups.single().kind)
        assertEquals("[[5,99]]", EndTarget("Zen", listOf(5 to 99L)).request(true).getJSONArray("processes").toString())
    }
}
