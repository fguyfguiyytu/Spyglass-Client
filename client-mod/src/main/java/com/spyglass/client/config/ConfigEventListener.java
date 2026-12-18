package com.spyglass.client.config;

/**
 * Optional observer for completed asynchronous configuration operations.
 * Invoked from the worker thread; listeners must be thread-safe and must not
 * touch OpenGL or Minecraft client state directly.
 */
public interface ConfigEventListener {
    void onConfigOperation(boolean success, String message);
}
