package com.designviewer.app.ui.testing

/**
 * Centralized, stable Compose test tags used by instrumented UI journeys and
 * state-restoration tests without relying on brittle text or screen coordinates.
 */
object DvTestTags {
    // Home Gallery & Navigation
    const val HOME_SCREEN = "home_screen"
    const val HOME_SIDEBAR = "home_sidebar"
    const val HOME_SIDEBAR_COLLAPSE = "home_sidebar_collapse"
    const val HOME_NAV_ALL = "home_nav_all"
    const val HOME_NAV_PINNED = "home_nav_pinned"
    const val HOME_NAV_RECENT = "home_nav_recent"
    const val HOME_NAV_PROJECTS = "home_nav_projects"
    const val HOME_OPEN_SETTINGS = "home_open_settings"
    const val HOME_OPEN_FILE_BTN = "home_open_file_btn"
    const val HOME_SEARCH_INPUT = "home_search_input"
    const val HOME_SEARCH_CLEAR = "home_search_clear"
    const val HOME_FILTER_ALL = "home_filter_all"
    fun homeFilterFormat(formatName: String) = "home_filter_$formatName"
    const val HOME_SORT_BTN = "home_sort_btn"
    const val HOME_VIEW_GRID = "home_view_grid"
    const val HOME_VIEW_LIST = "home_view_list"
    const val HOME_GRID = "home_grid"
    const val HOME_LIST = "home_list"
    const val HOME_EMPTY_STATE = "home_empty_state"
    const val HOME_RESET_FILTERS_BTN = "home_reset_filters_btn"
    const val HOME_CLEAR_RECENTS_BTN = "home_clear_recents_btn"
    const val HOME_PROJECTS_VIEW = "home_projects_view"
    const val HOME_PROJECT_NAME_INPUT = "home_project_name_input"
    const val HOME_PROJECT_CREATE_BTN = "home_project_create_btn"

    // Studio Chrome & Overlays
    const val FILE_PILL = "file_pill"
    const val FILE_PILL_BACK = "file_pill_back"
    const val FILE_PILL_INFO_BTN = "file_pill_info_btn"
    const val ACTION_PILL_LAYERS = "action_pill_layers"
    const val ACTION_PILL_SHARE = "action_pill_share"
    const val ACTION_PILL_PRESENTATION = "action_pill_presentation"
    const val ACTION_PILL_MORE = "action_pill_more"
    fun toolRailItem(modeName: String) = "tool_rail_$modeName"
    const val ZOOM_PILL = "zoom_pill"
    const val ZOOM_FIT_BTN = "zoom_fit_btn"
    const val STUDIO_LOADING_OVERLAY = "studio_loading_overlay"
    const val STUDIO_ERROR_DIALOG = "studio_error_dialog"
    const val STUDIO_ERROR_OK_BTN = "studio_error_ok_btn"
    const val DV_TOAST = "dv_toast"

    // 2D Layers Panel
    const val LAYERS_PANEL = "layers_panel"
    const val LAYERS_SEARCH_INPUT = "layers_search_input"
    const val LAYERS_SHOW_ALL = "layers_show_all"
    const val LAYERS_HIDE_ALL = "layers_hide_all"
    const val LAYERS_UNDO = "layers_undo"
    const val LAYERS_REDO = "layers_redo"
    fun layerRow(id: Int) = "layers_row_$id"

    // 3D Model Studio
    const val MODEL3D_PANE = "model3d_pane"
    const val MODEL3D_ELEMENTS_SEARCH = "model3d_elements_search"
    const val MODEL3D_SHOW_ALL = "model3d_show_all"
    const val MODEL3D_HIDE_ALL = "model3d_hide_all"
    const val MODEL3D_SOLO_BANNER = "model3d_solo_banner"
    fun model3dPart(id: Int) = "model3d_part_$id"

    // Sheets & Dialogs
    const val INSPECTOR_SHEET = "inspector_sheet"
    const val INSPECTOR_COPY_BTN = "inspector_copy_btn"
    const val INSPECTOR_CLOSE_BTN = "inspector_close_btn"
    const val EXPORT_DIALOG = "export_dialog"
    fun exportFormat(name: String) = "export_format_$name"
    fun exportScale(name: String) = "export_scale_$name"
    const val EXPORT_SAVE_BTN = "export_save_btn"
    const val SETTINGS_DIALOG = "settings_dialog"
    fun settingsLang(code: String) = "settings_lang_$code"
    fun settingsTheme(code: String) = "settings_theme_$code"
    fun settingsProfile(code: String) = "settings_profile_$code"
    const val SETTINGS_CLOSE_BTN = "settings_close_btn"
}
