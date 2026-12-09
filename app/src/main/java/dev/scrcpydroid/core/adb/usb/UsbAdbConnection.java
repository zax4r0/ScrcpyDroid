package dev.scrcpydroid.core.adb.usb;

import java.io.IOException;
import java.net.Socket;

import dadb.AdbConnection;
import dadb.AdbKeyPair;
import dadb.AdbStream;

/** Adapts dadb's JVM connection API without opening a local TCP port. */
public final class UsbAdbConnection implements AutoCloseable {
    private final AdbConnection connection;

    public UsbAdbConnection(Socket usbSocket, AdbKeyPair keys) {
        connection = AdbConnection.Companion.connect(usbSocket, keys);
    }

    public AdbStream open(String destination) throws IOException {
        return connection.open(destination);
    }

    @Override
    public void close() {
        connection.close();
    }
}
