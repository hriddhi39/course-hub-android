package com.coursehub.hriddhi.lms

import com.coursehub.hriddhi.lms.core.updater.UpdateVersionComparator
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateVersionComparatorTest {
    @Test
    fun detectsHigherVersionCode() {
        assertTrue(UpdateVersionComparator.isNewer(1, "1.0.0", 2, "1.0.0"))
    }

    @Test
    fun detectsHigherSemanticVersion() {
        assertTrue(UpdateVersionComparator.isNewer(1, "1.0.0", 1, "1.1.0"))
        assertTrue(UpdateVersionComparator.isNewer(1, "1.2.3", 1, "2.0.0"))
    }

    @Test
    fun rejectsSameOrOlderVersion() {
        assertFalse(UpdateVersionComparator.isNewer(2, "1.1.0", 2, "1.1.0"))
        assertFalse(UpdateVersionComparator.isNewer(3, "1.2.0", 2, "1.1.9"))
    }
}
