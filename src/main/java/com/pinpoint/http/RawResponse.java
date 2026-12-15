package com.pinpoint.http;

/** Lets a handler return bytes (e.g. an uploaded photo) instead of JSON. */
public record RawResponse(int status, String contentType, byte[] body, String cacheControl) { }
