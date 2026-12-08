package org.gu.fms.server.settings;

import org.gu.fms.server.account.Role;

/**
 * Something whose changes are reserved to some roles: a section of Settings ({@link SettingsSection}) or a module
 * ({@link ModuleArea}). Reading stays open to every member; {@link SettingsAccess#requireEdit} refuses the change.
 */
public interface EditArea {

    boolean editableBy(Role role);
}
