package com.sauravultra.displaytuner;

interface IShellService {
    String runCommand(in String[] args) = 1;
    void destroy() = 16777114;
}
