package com.lighthouse.android

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout

/**
 * Editor of the on-screen pad: move, resize, hide and "hold" buttons.
 *
 * It only changes translation, scale and visibility of the views in
 * touchcontrol_overlay.xml, so the layout and the input code stay as they are.
 * The "Editar" button appears while the game menu is open.
 */
class ControlsEditor(private val activity: Activity) {

    private class Item(
        val key: String,
        val label: String,
        val views: List<View>,
        val canHide: Boolean,
        val canHold: Boolean
    ) {
        var dx = 0f
        var dy = 0f
        var scale = 1f
        var hidden = false
        var hold = false
        var held = false
        var proxy: View? = null
    }

    private val prefs = activity.getSharedPreferences("controls_layout", Context.MODE_PRIVATE)
    private val density = activity.resources.displayMetrics.density
    private val items = ArrayList<Item>()

    private lateinit var content: ViewGroup
    private lateinit var group: View
    private lateinit var menuButton: View
    private lateinit var modsButton: View
    private lateinit var editButton: Button

    private var editor: FrameLayout? = null
    private var canvasView: View? = null
    private var hideButton: Button? = null
    private var holdButton: Button? = null
    private var selected: Item? = null
    private var groupVisibility = View.VISIBLE

    fun install() {
        content = activity.findViewById(android.R.id.content)
        group = activity.findViewById(R.id.button_group)
        menuButton = activity.findViewById(R.id.buttonMenu)
        modsButton = activity.findViewById(R.id.buttonMods)

        add("l", "L", listOf(R.id.buttonL), canHold = true)
        add("z", "Z", listOf(R.id.buttonZ), canHold = true)
        add("r", "R", listOf(R.id.buttonR), canHold = true)
        add("a", "A", listOf(R.id.buttonA), canHold = true)
        add("b", "B", listOf(R.id.buttonB), canHold = true)
        add("cup", "C arriba", listOf(R.id.buttonCUp), canHold = true)
        add("cdown", "C abajo", listOf(R.id.buttonCDown), canHold = true)
        add("cleft", "C izq.", listOf(R.id.buttonCLeft), canHold = true)
        add("cright", "C der.", listOf(R.id.buttonCRight), canHold = true)
        add("start", "Start", listOf(R.id.buttonStart))
        add("stick", "Stick", listOf(R.id.left_joystick))
        add(
            "dpad", "Cruceta",
            listOf(
                R.id.dpadCross, R.id.buttonDpadUp, R.id.buttonDpadDown,
                R.id.buttonDpadLeft, R.id.buttonDpadRight
            )
        )
        add("menu", "Menu", listOf(R.id.buttonMenu), canHide = false)
        add("eye", "Ojo", listOf(R.id.buttonToggle), canHide = false)

        editButton = Button(activity).apply {
            text = "Editar"
            textSize = 12f
            visibility = View.GONE
            setOnClickListener { open() }
        }
        content.addView(
            editButton,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        )

        content.viewTreeObserver.addOnPreDrawListener {
            refresh()
            true
        }
        content.viewTreeObserver.addOnWindowFocusChangeListener(
            ViewTreeObserver.OnWindowFocusChangeListener { focused ->
                if (!focused) items.forEach { release(it) }
            }
        )
    }

    private fun add(
        key: String,
        label: String,
        ids: List<Int>,
        canHide: Boolean = true,
        canHold: Boolean = false
    ) {
        val views = ids.map { activity.findViewById<View>(it) }
        val item = Item(key, label, views, canHide, canHold)
        item.dx = prefs.getFloat("$key.dx", 0f)
        item.dy = prefs.getFloat("$key.dy", 0f)
        item.scale = prefs.getFloat("$key.scale", 1f)
        item.hidden = prefs.getBoolean("$key.hidden", false)
        item.hold = prefs.getBoolean("$key.hold", false)
        if (canHold) item.proxy = createProxy(item)
        items.add(item)
    }

    /** A clear view over a "hold" button: one tap presses it, the next releases it. */
    @SuppressLint("ClickableViewAccessibility")
    private fun createProxy(item: Item): View {
        val target = item.views[0]
        val proxy = View(activity)
        proxy.visibility = View.GONE
        proxy.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                item.held = !item.held
                send(target, if (item.held) MotionEvent.ACTION_DOWN else MotionEvent.ACTION_UP)
            }
            true
        }
        (target.parent as ViewGroup).addView(proxy, ViewGroup.LayoutParams(1, 1))
        return proxy
    }

    private fun send(target: View, action: Int) {
        val now = SystemClock.uptimeMillis()
        val event = MotionEvent.obtain(
            now, now, action, target.width / 2f, target.height / 2f, 0
        )
        target.dispatchTouchEvent(event)
        event.recycle()
    }

    private fun release(item: Item) {
        if (item.held) {
            item.held = false
            send(item.views[0], MotionEvent.ACTION_UP)
        }
    }

    private fun refresh() {
        val editing = editor != null
        items.forEach { apply(it, editing) }

        val wanted = if (!editing && modsButton.visibility == View.VISIBLE) View.VISIBLE else View.GONE
        if (editButton.visibility != wanted) editButton.visibility = wanted
        editButton.x = menuButton.left + menuButton.translationX - editButton.width - 8 * density
        editButton.y = menuButton.top + menuButton.translationY
    }

    private fun apply(item: Item, editing: Boolean) {
        val bounds = RectF()
        item.views.forEach {
            bounds.union(it.left.toFloat(), it.top.toFloat(), it.right.toFloat(), it.bottom.toFloat())
        }
        item.views.forEach {
            val centerX = (it.left + it.right) / 2f
            val centerY = (it.top + it.bottom) / 2f
            it.translationX = item.dx + (centerX - bounds.centerX()) * (item.scale - 1f)
            it.translationY = item.dy + (centerY - bounds.centerY()) * (item.scale - 1f)
            it.scaleX = item.scale
            it.scaleY = item.scale
            if (item.canHide) {
                it.visibility = if (item.hidden && !editing) View.INVISIBLE else View.VISIBLE
                it.alpha = if (item.hidden) 0.3f else 1f
            }
        }

        val proxy = item.proxy ?: return
        val target = item.views[0]
        val active = item.hold && !item.hidden && !editing
        if (!active || !target.isShown) release(item)
        val wanted = if (active) View.VISIBLE else View.GONE
        if (proxy.visibility != wanted) proxy.visibility = wanted
        val params = proxy.layoutParams
        if (params.width != target.width || params.height != target.height) {
            params.width = target.width
            params.height = target.height
            proxy.layoutParams = params
        }
        proxy.x = target.left + target.translationX
        proxy.y = target.top + target.translationY
        proxy.scaleX = item.scale
        proxy.scaleY = item.scale
    }

    /** Position of an item on top of the editor. */
    private fun areaOf(item: Item): RectF {
        val origin = IntArray(2)
        editor?.getLocationOnScreen(origin)
        val area = RectF()
        item.views.forEach {
            val location = IntArray(2)
            it.getLocationOnScreen(location)
            val left = (location[0] - origin[0]).toFloat()
            val top = (location[1] - origin[1]).toFloat()
            area.union(left, top, left + it.width * it.scaleX, top + it.height * it.scaleY)
        }
        return area
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun open() {
        groupVisibility = group.visibility
        group.visibility = View.VISIBLE
        selected = null

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val canvasLayer = object : View(activity) {
            override fun onDraw(canvas: Canvas) {
                canvas.drawColor(0x99000000.toInt())
                items.forEach { item ->
                    val area = areaOf(item)
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = (if (item === selected) 3f else 1f) * density
                    paint.color = if (item === selected) Color.YELLOW else Color.WHITE
                    canvas.drawRect(area, paint)
                    paint.style = Paint.Style.FILL
                    paint.textSize = 11f * density
                    paint.textAlign = Paint.Align.CENTER
                    var label = item.label
                    if (item.hidden) label += " (oculto)"
                    if (item.hold) label += " (fijo)"
                    canvas.drawText(label, area.centerX(), area.centerY() + 4 * density, paint)
                }
            }
        }

        var lastX = 0f
        var lastY = 0f
        var dragging: Item? = null
        canvasLayer.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    // The smallest area under the finger wins when items overlap.
                    dragging = items
                        .filter { areaOf(it).contains(event.x, event.y) }
                        .minByOrNull { areaOf(it).width() * areaOf(it).height() }
                    selected = dragging
                    lastX = event.x
                    lastY = event.y
                    updateToolbar()
                }
                MotionEvent.ACTION_MOVE -> dragging?.let {
                    val area = areaOf(it)
                    val moveX = (event.x - lastX)
                        .coerceIn(-area.centerX(), view.width - area.centerX())
                    val moveY = (event.y - lastY)
                        .coerceIn(-area.centerY(), view.height - area.centerY())
                    it.dx += moveX
                    it.dy += moveY
                    lastX = event.x
                    lastY = event.y
                    apply(it, true)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> dragging = null
            }
            view.invalidate()
            true
        }

        val toolbar = LinearLayout(activity).apply { orientation = LinearLayout.HORIZONTAL }
        toolbar.addView(toolButton("-") { resize(-0.1f) })
        toolbar.addView(toolButton("+") { resize(0.1f) })
        hideButton = toolButton("Ocultar") {
            selected?.let { if (it.canHide) it.hidden = !it.hidden }
        }
        holdButton = toolButton("Mantener") {
            selected?.let { if (it.canHold) it.hold = !it.hold }
        }
        toolbar.addView(hideButton!!)
        toolbar.addView(holdButton!!)
        toolbar.addView(toolButton("Reiniciar") { reset() })
        toolbar.addView(toolButton("Listo") { close() })

        val layer = FrameLayout(activity)
        layer.addView(canvasLayer)
        layer.addView(
            toolbar,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )
        editor = layer
        canvasView = canvasLayer
        content.addView(layer)
        updateToolbar()
    }

    private fun toolButton(label: String, action: () -> Unit): Button {
        return Button(activity).apply {
            text = label
            textSize = 12f
            minWidth = 0
            minimumWidth = (48 * density).toInt()
            setOnClickListener {
                action()
                if (editor != null) {
                    items.forEach { apply(it, true) }
                    updateToolbar()
                    canvasView?.invalidate()
                }
            }
        }
    }

    private fun updateToolbar() {
        val item = selected
        hideButton?.isEnabled = item?.canHide == true
        hideButton?.text = if (item?.hidden == true) "Mostrar" else "Ocultar"
        holdButton?.isEnabled = item?.canHold == true
        holdButton?.text = if (item?.hold == true) "Soltar" else "Mantener"
    }

    private fun resize(step: Float) {
        selected?.let { it.scale = (it.scale + step).coerceIn(0.5f, 2f) }
    }

    private fun reset() {
        items.forEach {
            it.dx = 0f
            it.dy = 0f
            it.scale = 1f
            it.hidden = false
            it.hold = false
        }
    }

    private fun close() {
        val edit = prefs.edit()
        items.forEach {
            edit.putFloat("${it.key}.dx", it.dx)
            edit.putFloat("${it.key}.dy", it.dy)
            edit.putFloat("${it.key}.scale", it.scale)
            edit.putBoolean("${it.key}.hidden", it.hidden)
            edit.putBoolean("${it.key}.hold", it.hold)
        }
        edit.apply()

        editor?.let { content.removeView(it) }
        editor = null
        canvasView = null
        group.visibility = groupVisibility
        content.invalidate()
    }
}
