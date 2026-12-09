package dev.scrcpydroid.core.scrcpy

import org.junit.Test

class DeviceIdentityTest {
    @Test fun recognizesExistingProfilesSavedWithEitherIdentifier() {
        verifyDeviceIdentity("serial123", "", "0123456789abcdef", "serial123")
        verifyDeviceIdentity("0123456789abcdef", "", "0123456789abcdef", "serial123")
        verifyDeviceIdentity("0123456789abcdef", "serial123", "serial123", "serial123")
    }

    @Test(expected = DeviceIdentityException::class)
    fun rejectsDifferentDeviceAtReusedEndpoint() {
        verifyDeviceIdentity("0123456789abcdef", "serial123", "fedcba9876543210", "serial456")
    }

    @Test(expected = DeviceIdentityException::class)
    fun rejectsMissingIdentityForSavedDevice() {
        verifyDeviceIdentity("0123456789abcdef", "serial123", "", "")
    }
}
