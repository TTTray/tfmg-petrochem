-- The control room of TFMG: Petrochemical Works on the command line. "help dcs" tells more.
local room = peripheral.find("control_room")
if not room then printError("No Control Computer next to this computer or on its network") return end

local args = { ... }
local verb = table.remove(args, 1) or "show"

local function number(v)
  if v == nil then return "?" end
  if v == math.floor(v) then return ("%d"):format(v) end
  return ("%.1f"):format(v)
end

local function sorted(t)
  local keys = {}
  for k in pairs(t) do keys[#keys + 1] = k end
  table.sort(keys)
  return keys
end

local function answer(ok, why)
  if ok then print("Done") else printError(why) end
end

local function show(out)
  if out.setTextScale then out.setTextScale(0.5) end
  local color = out.isColor()
  local function put(x, y, text, fg)
    out.setCursorPos(x, y)
    out.setTextColor(color and fg or colors.white)
    out.write(text)
  end
  while true do
    local w, h = out.getSize()
    local all, alarms = room.devices(), room.alarms()
    local stopped, why = room.isStopped()
    out.setBackgroundColor(colors.black)
    out.clear()
    put(1, 1, room.getName():sub(1, w), colors.yellow)
    local y = 2
    if stopped then put(1, y, ("EMERGENCY STOP: " .. why):sub(1, w), colors.red) y = y + 1 end
    for i = 1, math.min(#alarms, 3) do
      put(1, y, ("! " .. alarms[i].text):sub(1, w), alarms[i].priority > 1 and colors.red or colors.orange)
      y = y + 1
    end
    for _, tag in ipairs(sorted(all)) do
      if y > h then break end
      local d = all[tag]
      local value = d.signal and number(d.values[d.main]) .. " " .. d.unit or "no signal"
      local off = d.values.on == 0
      put(1, y, tag, not d.signal and colors.gray or off and colors.lightGray or colors.lime)
      put(math.max(#tag + 2, w - #value + 1), y, value, d.signal and colors.white or colors.gray)
      y = y + 1
    end
    local timer = os.startTimer(1)
    repeat
      local e, a = os.pullEvent()
      if e == "key" and out == term.current() then term.setBackgroundColor(colors.black) term.clear() term.setCursorPos(1, 1) sleep(0) return end
    until e == "timer" and a == timer or e == "dcs_alarm" or e == "dcs_stop"
  end
end

if verb == "show" then
  show(args[1] and peripheral.wrap(args[1]) or peripheral.find("monitor") or term.current())
elseif verb == "list" then
  local all = room.devices()
  local lines = {}
  for _, tag in ipairs(sorted(all)) do
    local d = all[tag]
    lines[#lines + 1] = { tag, d.kind, d.signal and number(d.values[d.main]) .. " " .. d.unit or "no signal" }
  end
  textutils.pagedTabulate(table.unpack(lines))
elseif verb == "read" and args[1] then
  if args[2] then
    print(number(room.read(args[1], args[2])))
  else
    local d = room.device(args[1])
    if not d then printError("There is no " .. args[1]) return end
    for _, k in ipairs(sorted(d.values)) do print(k .. " = " .. number(d.values[k])) end
  end
elseif verb == "set" and #args >= 2 then
  local v = args[#args]
  v = v == "on" and 1 or v == "off" and 0 or tonumber(v)
  if not v then printError("Not a number: " .. args[#args]) return end
  if #args > 2 then answer(room.write(args[1], args[2], v)) elseif args[2] == "on" or args[2] == "off" then answer(room.write(args[1], "on", v)) else answer(room.write(args[1], v)) end
elseif verb == "start" and args[1] then
  answer(room.start(table.concat(args, " ")))
elseif verb == "alarms" then
  local list = room.alarms()
  if #list == 0 then print("No alarms") end
  for _, a in ipairs(list) do print((a.active and "ON   " or "over ") .. a.text) end
elseif verb == "stop" then
  room.emergencyStop(args[1] and table.concat(args, " ") or nil)
  print("Stopped. Only a person can reset it, at the control room")
elseif verb == "save" and args[1] then
  local f = fs.open(shell.resolve(args[1]), "w")
  f.write((room.getProgram()))
  f.close()
  print("Program of the plant saved to " .. args[1])
elseif verb == "load" and args[1] then
  local f = fs.open(shell.resolve(args[1]), "r")
  if not f then printError("No such file") return end
  local text = f.readAll()
  f.close()
  answer(room.setProgram(text))
else
  print("dcs show [monitor]   dcs list")
  print("dcs read TK-1 [level]")
  print("dcs set M-1 [speed] 128   dcs set M-1 off")
  print("dcs start <sequence>   dcs alarms   dcs stop")
  print("dcs save <file>   dcs load <file>")
end
