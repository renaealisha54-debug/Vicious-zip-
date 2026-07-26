package com.rae.viciouszip.shizuku;

// Runs inside a process granted shell UID by Shizuku.
// Every method here actually executes with shell privileges, not the app's normal sandbox.
interface IPrivilegedService {
    // Runs a shell command and returns combined stdout+stderr plus exit code as "<exit>\n<output>"
    String execCommand(in String command);

    // Convenience: returns the UID this service is actually running as (should be 2000 = shell)
    int getRunningUid();

    void destroy();
}
