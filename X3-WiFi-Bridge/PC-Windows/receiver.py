import json, socket
import vgamepad as vg

PORT = 26760
pad = vg.VX360Gamepad()
buttons = {
    19: vg.XUSB_BUTTON.XUSB_GAMEPAD_DPAD_UP,
    20: vg.XUSB_BUTTON.XUSB_GAMEPAD_DPAD_DOWN,
    21: vg.XUSB_BUTTON.XUSB_GAMEPAD_DPAD_LEFT,
    22: vg.XUSB_BUTTON.XUSB_GAMEPAD_DPAD_RIGHT,
    96: vg.XUSB_BUTTON.XUSB_GAMEPAD_A,
    97: vg.XUSB_BUTTON.XUSB_GAMEPAD_B,
    99: vg.XUSB_BUTTON.XUSB_GAMEPAD_X,
    100: vg.XUSB_BUTTON.XUSB_GAMEPAD_Y,
    102: vg.XUSB_BUTTON.XUSB_GAMEPAD_LEFT_SHOULDER,
    103: vg.XUSB_BUTTON.XUSB_GAMEPAD_RIGHT_SHOULDER,
    108: vg.XUSB_BUTTON.XUSB_GAMEPAD_START,
    109: vg.XUSB_BUTTON.XUSB_GAMEPAD_BACK,
    106: vg.XUSB_BUTTON.XUSB_GAMEPAD_LEFT_THUMB,
    107: vg.XUSB_BUTTON.XUSB_GAMEPAD_RIGHT_THUMB,
}
pressed = set()

def clamp(v, lo, hi): return max(lo, min(hi, float(v)))

def handle(m):
    if m.get("type") == "key":
        code, down = int(m.get("code", -1)), bool(m.get("down"))
        b = buttons.get(code)
        if b is None: return
        if down and code not in pressed:
            pad.press_button(button=b); pressed.add(code)
        elif not down and code in pressed:
            pad.release_button(button=b); pressed.remove(code)
        pad.update()
    elif m.get("type") == "axes":
        a = m.get("axes", {})
        pad.left_joystick(x_value=int(clamp(a.get("x",0),-1,1)*32767),
                          y_value=int(-clamp(a.get("y",0),-1,1)*32767))
        pad.right_joystick(x_value=int(clamp(a.get("rx",0),-1,1)*32767),
                           y_value=int(-clamp(a.get("ry",0),-1,1)*32767))
        pad.left_trigger(value=int(clamp(a.get("lt",0),0,1)*255))
        pad.right_trigger(value=int(clamp(a.get("rt",0),0,1)*255))
        pad.update()

sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
sock.bind(("0.0.0.0", PORT))
print(f"X3 Wi-Fi Bridge escuchando en UDP {PORT}. Ctrl+C para salir.")
try:
    while True:
        data, addr = sock.recvfrom(4096)
        try: handle(json.loads(data.decode("utf-8")))
        except Exception as exc: print("Paquete inválido:", exc)
except KeyboardInterrupt:
    pass
finally:
    for code in list(pressed):
        if code in buttons: pad.release_button(button=buttons[code])
    pad.update()
    sock.close()
