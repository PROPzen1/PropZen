/**
 * Small cross-cutting pieces every module may use (security helpers, Redis helpers,
 * common web errors, app-wide config). Declared open so its sub-packages are usable
 * from other modules. Business logic never belongs here.
 */
@ApplicationModule(type = ApplicationModule.Type.OPEN)
package com.propzen.shared;

import org.springframework.modulith.ApplicationModule;
