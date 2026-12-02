package com.explorash.app.feature.privileged;

interface IShizukuShell {
    String[] execute(String command, in byte[] stdin);
}
