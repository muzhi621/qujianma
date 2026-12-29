package com.example.pickupwidget.widget

/** 4x2 深色时间线小部件（4 行槽位） */
class PickupWidgetProvider : BasePickupWidgetProvider(
    size = WidgetActions.SIZE_TIMELINE,
    pageKey = WidgetRefresher.PAGE_KEY_TIMELINE,
    slotCount = 4
)
