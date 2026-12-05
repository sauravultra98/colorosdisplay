package com.sauravultra.displaytuner;

import android.os.ParcelFileDescriptor;

interface IShellService {
    String runCommand(in String[] args) = 1;
    String installApk(in ParcelFileDescriptor pfd, long sizeBytes) = 2;
    void destroy() = 16777114;
}
