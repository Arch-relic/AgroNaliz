package ru.fo6osik.workjournal

import org.junit.Assert.*
import org.junit.Test

class WarehouseRulesTest {
    @Test fun columnsChangeAtFive() {
        for (count in 0..4) assertEquals(1, WarehouseRules.columns(count))
        for (count in 5..12) assertEquals(2, WarehouseRules.columns(count))
    }
    @Test fun validatesNameStatusAndResourceMask() {
        val item = Warehouse(name = "Зерновой", status = WarehouseRules.MAIN, resources = 31)
        WarehouseRules.validate(item)
        assertTrue(runCatching { WarehouseRules.validate(item.copy(name = " ")) }.isFailure)
        assertTrue(runCatching { WarehouseRules.validate(item.copy(status = "unknown")) }.isFailure)
        assertTrue(runCatching { WarehouseRules.validate(item.copy(resources = 32)) }.isFailure)
    }
}
