package com.monoui.app.grant;

interface IPrivilegeService {
    // Reserved Shizuku UserService destroy transaction.
    void destroy() = 16777114;

    boolean grantSecureSettings() = 1;

    String setThemedIcons(String launcherPkg, boolean enable) = 2;
}
