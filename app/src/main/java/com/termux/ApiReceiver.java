package com.termux;

/**
 * TermuxPlus: manifest-declared bridge that lets the bundled Termux:API shell client
 * (`$PREFIX/libexec/termux-api`) reach the API implementation that now lives in the same APK.
 *
 * The upstream client hard-codes the component `com.termux.api/.TermuxApiReceiver`. Since
 * TermuxPlus ships a single APK with applicationId `com.termux`, the build script rewrites that
 * string in the prebuilt client binary to `com.termux/.ApiReceiver`, which resolves to this class.
 *
 * The implementation itself is the unmodified upstream {@link com.termux.api.TermuxApiReceiver}.
 */
public class ApiReceiver extends com.termux.api.TermuxApiReceiver {
}
