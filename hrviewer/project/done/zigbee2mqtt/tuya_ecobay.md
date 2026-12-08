Heizungsthermostat zigbee2mqtt

bff80ca0f0c75074c232qe

{
  "result": {
    "model": "{\"modelId\":\"000004p85j\",\"services\":[{\"actions\":[],\"code\":\"\",\"description\":\"\",\"events\":[],\"name\":\"默认服务\",\"properties\":[{\"abilityId\":3,\"accessMode\":\"ro\",\"code\":\"work_state\",\"description\":\"\",\"extensions\":{\"iconName\":\"icon-zhuangtai\",\"attribute\":\"1152\"},\"name\":\"work_state\",\"typeSpec\":{\"type\":\"enum\",\"range\":[\"standy\",\"heating\"]}},{\"abilityId\":8,\"accessMode\":\"rw\",\"code\":\"window_check\",\"description\":\"\",\"extensions\":{\"iconName\":\"icon-dp_shake\"},\"name\":\"开窗检测\",\"typeSpec\":{\"type\":\"bool\"}},{\"abilityId\":10,\"accessMode\":\"rw\",\"code\":\"frost\",\"description\":\"\",\"extensions\":{\"iconName\":\"icon-chushuang\"},\"name\":\"防霜冻功能\",\"typeSpec\":{\"type\":\"bool\"}},{\"abilityId\":27,\"accessMode\":\"rw\",\"code\":\"temp_correction\",\"description\":\"\",\"extensions\":{\"iconName\":\"icon-wendu1\"},\"name\":\"温度校准\",\"typeSpec\":{\"type\":\"value\",\"max\":6,\"min\":-6,\"scale\":0,\"step\":1,\"unit\":\"\"}},{\"abilityId\":40,\"accessMode\":\"rw\",\"code\":\"child_lock\",\"description\":\"\",\"extensions\":{\"iconName\":\"icon-dp_lock\"},\"name\":\"童锁\",\"typeSpec\":{\"type\":\"bool\"}},{\"abilityId\":101,\"accessMode\":\"rw\",\"code\":\"switch\",\"description\":\"\",\"name\":\"开关\",\"typeSpec\":{\"type\":\"bool\"}},{\"abilityId\":102,\"accessMode\":\"ro\",\"code\":\"current_temp\",\"description\":\"5℃ = 50 , 50℃ = 500\",\"extensions\":{\"iconName\":\"icon-dp_temp\",\"attribute\":\"2\",\"trigger\":\"direct\"},\"name\":\"当前温度\",\"typeSpec\":{\"type\":\"value\",\"max\":700,\"min\":0,\"scale\":1,\"step\":1,\"unit\":\"℃\"}},{\"abilityId\":103,\"accessMode\":\"rw\",\"code\":\"set_temp\",\"description\":\"5℃= 50, 30℃=300\",\"extensions\":{\"iconName\":\"icon-dp_temp\",\"attribute\":\"2\"},\"name\":\"设置温度\",\"typeSpec\":{\"type\":\"value\",\"max\":300,\"min\":50,\"scale\":1,\"step\":5,\"unit\":\"℃\"}},{\"abilityId\":104,\"accessMode\":\"ro\",\"code\":\"motor_opening\",\"description\":\"电压开度%\",\"name\":\"加热时间\",\"typeSpec\":{\"type\":\"value\",\"max\":100,\"min\":0,\"scale\":1,\"step\":1,\"unit\":\"%\"}},{\"abilityId\":105,\"accessMode\":\"ro\",\"code\":\"battery_power\",\"description\":\"电池电量\\n1 为电池电量报警\",\"extensions\":{\"scope\":\"fault\"},\"name\":\"电池电量报警\",\"typeSpec\":{\"type\":\"bitmap\",\"label\":[\"bit0\"],\"maxlen\":1}},{\"abilityId\":106,\"accessMode\":\"rw\",\"code\":\"a_key_home\",\"description\":\"APP上有一键离家功能，TRV进入节能模式设定温度固定为16℃.\",\"name\":\"离家\",\"typeSpec\":{\"type\":\"bool\"}},{\"abilityId\":107,\"accessMode\":\"rw\",\"code\":\"prog_mode\",\"description\":\"1 为 1天编程 1-7;\\n2 为 2天编程 1-5、6-7;\\n3 为 3 天编程 1-5、6、7；\\n4 为 7 天编程 1、2、3、4、5、6、7；\\n目前只做7天编程\",\"name\":\"编程模式\",\"typeSpec\":{\"type\":\"raw\",\"maxlen\":128}},{\"abilityId\":108,\"accessMode\":\"rw\",\"code\":\"prog_switch\",\"description\":\"\",\"name\":\"编程开关\",\"typeSpec\":{\"type\":\"bool\"}},{\"abilityId\":109,\"accessMode\":\"rw\",\"code\":\"prog_data\",\"description\":\"BYTE0,BYTE1, 第一段温度,第一段时间,第二段温度,第二段时间,第三段温度,第三段时间,第四段温度,第四段时间；\\n\\nBYTE0 : 1星期一,2星期二,3星期三,4星期四,5星期五,6星期六,7星期天;\\nBYTE1 : 1为1天编程模式, ,2为2天编程模式,3为3天,4为7天,目前只有7天.\\n\\n时间：6:30 = 6*60+30;\\n温度: 25.5℃ = 25.5*10 = 255\\n\",\"name\":\"编程数据（作废，先别删）\",\"typeSpec\":{\"type\":\"raw\",\"maxlen\":128}},{\"abilityId\":110,\"accessMode\":\"ro\",\"code\":\"historical_day_set\",\"description\":\"BYTE0,BYTE1....BYTE23;\\n\\nBYTE0.....BYTE23： 为数据  每个数据一个字节\",\"name\":\"历史数据协议（日-设定温度）\",\"typeSpec\":{\"type\":\"raw\",\"maxlen\":128}},{\"abilityId\":111,\"accessMode\":\"rw\",\"code\":\"system_time\",\"description\":\"BYTE0, BYTE1,BYTE2,BYTE3,BYTE4,BYTE5;\\n\\nBYTE0: 年  :2000-2250, 0-250;\\nBYTE1: 月  :1-12;\\nBYTE2: 日 : 1-31;\\nBYTE3: 时: 0-23;\\nBYTE4: 分: 0-59;\\nBYTE5: 秒：0-59；\",\"name\":\"系统时间同步（未启用）\",\"typeSpec\":{\"type\":\"raw\",\"maxlen\":128}},{\"abilityId\":112,\"accessMode\":\"ro\",\"code\":\"historical_week_set\",\"description\":\"BYTE0,BYTE1....BYTE6;\\n\\nBYTE0.....BYTE6： 为数据  每个数据一个字节\",\"name\":\"历史数据协议（周-设定温度）\",\"typeSpec\":{\"type\":\"raw\",\"maxlen\":128}},{\"abilityId\":113,\"accessMode\":\"ro\",\"code\":\"historical_month_set\",\"description\":\"BYTE0,BYTE1....BYTE30;\\n\\nBYTE0.....BYTE30： 为数据  每个数据一个字节\",\"name\":\"历史数据协议（月-设定温度）\",\"typeSpec\":{\"type\":\"raw\",\"maxlen\":128}},{\"abilityId\":114,\"accessMode\":\"ro\",\"code\":\"historical_year_set\",\"description\":\"BYTE0,BYTE1....BYTE11;\\n\\nBYTE0.....BYTE11： 为数据  每个数据一个字节\",\"name\":\"历史数据协议（年-设定温度）\",\"typeSpec\":{\"type\":\"raw\",\"maxlen\":128}},{\"abilityId\":115,\"accessMode\":\"ro\",\"code\":\"historical_day_now\",\"description\":\"\",\"name\":\"历史数据协议（日-当前温度）\",\"typeSpec\":{\"type\":\"raw\",\"maxlen\":128}},{\"abilityId\":116,\"accessMode\":\"ro\",\"code\":\"historical_week_now\",\"description\":\"\",\"name\":\"历史数据协议（周-当前温度）\",\"typeSpec\":{\"type\":\"raw\",\"maxlen\":128}},{\"abilityId\":117,\"accessMode\":\"ro\",\"code\":\"historical_month_now\",\"description\":\"\",\"name\":\"历史数据协议（月-当前温度）\",\"typeSpec\":{\"type\":\"raw\",\"maxlen\":128}},{\"abilityId\":118,\"accessMode\":\"ro\",\"code\":\"historical_year_now\",\"description\":\"\",\"name\":\"历史数据协议（年-当前温度）\",\"typeSpec\":{\"type\":\"raw\",\"maxlen\":128}},{\"abilityId\":119,\"accessMode\":\"ro\",\"code\":\"historical_day_pow\",\"description\":\"\",\"name\":\"历史数据协议（日-电机开度）\",\"typeSpec\":{\"type\":\"raw\",\"maxlen\":128}},{\"abilityId\":120,\"accessMode\":\"ro\",\"code\":\"historical_week_pow\",\"description\":\"\",\"name\":\"历史数据协议（周-电机开度）\",\"typeSpec\":{\"type\":\"raw\",\"maxlen\":128}},{\"abilityId\":121,\"accessMode\":\"ro\",\"code\":\"historical_month_pow\",\"description\":\"\",\"name\":\"历史数据协议（月-电机开度）\",\"typeSpec\":{\"type\":\"raw\",\"maxlen\":128}},{\"abilityId\":122,\"accessMode\":\"ro\",\"code\":\"historical_year_pow\",\"description\":\"\",\"name\":\"历史数据协议（年-电机开度）\",\"typeSpec\":{\"type\":\"raw\",\"maxlen\":128}},{\"abilityId\":123,\"accessMode\":\"rw\",\"code\":\"prog_data_1\",\"description\":\"BYTE0, 第一段温度,第一段时间,第二段温度,第二段时间,第三段温度,第三段时间,第四段温度,第四段时间；\\n\\nBYTE0 : 1为1天编程模式, ,2为2天编程模式,3为3天,4为7天,目前只有7天.\\n\\n时间：6:30 = 6*60+30;\\n温度: 25.5℃ = 25.5*10 = 255\",\"name\":\"编程数据（周一）\",\"typeSpec\":{\"type\":\"raw\",\"maxlen\":128}},{\"abilityId\":124,\"accessMode\":\"rw\",\"code\":\"prog_data_2\",\"description\":\"BYTE0, 第一段温度,第一段时间,第二段温度,第二段时间,第三段温度,第三段时间,第四段温度,第四段时间；\\n\\nBYTE0 : 1为1天编程模式, ,2为2天编程模式,3为3天,4为7天,目前只有7天.\\n\\n时间：6:30 = 6*60+30;\\n温度: 25.5℃ = 25.5*10 = 255\",\"name\":\"编程数据（周二）\",\"typeSpec\":{\"type\":\"raw\",\"maxlen\":128}},{\"abilityId\":125,\"accessMode\":\"rw\",\"code\":\"prog_data_3\",\"description\":\"BYTE0, 第一段温度,第一段时间,第二段温度,第二段时间,第三段温度,第三段时间,第四段温度,第四段时间；\\n\\nBYTE0 : 1为1天编程模式, ,2为2天编程模式,3为3天,4为7天,目前只有7天.\\n\\n时间：6:30 = 6*60+30;\\n温度: 25.5℃ = 25.5*10 = 255\",\"name\":\"编程数据（周三）\",\"typeSpec\":{\"type\":\"raw\",\"maxlen\":128}},{\"abilityId\":126,\"accessMode\":\"rw\",\"code\":\"prog_data_4\",\"description\":\"BYTE0, 第一段温度,第一段时间,第二段温度,第二段时间,第三段温度,第三段时间,第四段温度,第四段时间；\\n\\nBYTE0 : 1为1天编程模式, ,2为2天编程模式,3为3天,4为7天,目前只有7天.\\n\\n时间：6:30 = 6*60+30;\\n温度: 25.5℃ = 25.5*10 = 255\",\"name\":\"编程数据（周四）\",\"typeSpec\":{\"type\":\"raw\",\"maxlen\":128}},{\"abilityId\":127,\"accessMode\":\"rw\",\"code\":\"prog_data_5\",\"description\":\"BYTE0, 第一段温度,第一段时间,第二段温度,第二段时间,第三段温度,第三段时间,第四段温度,第四段时间；\\n\\nBYTE0 : 1为1天编程模式, ,2为2天编程模式,3为3天,4为7天,目前只有7天.\\n\\n时间：6:30 = 6*60+30;\\n温度: 25.5℃ = 25.5*10 = 255\",\"name\":\"编程数据（周五）\",\"typeSpec\":{\"type\":\"raw\",\"maxlen\":128}},{\"abilityId\":128,\"accessMode\":\"rw\",\"code\":\"prog_data_6\",\"description\":\"BYTE0, 第一段温度,第一段时间,第二段温度,第二段时间,第三段温度,第三段时间,第四段温度,第四段时间；\\n\\nBYTE0 : 1为1天编程模式, ,2为2天编程模式,3为3天,4为7天,目前只有7天.\\n\\n时间：6:30 = 6*60+30;\\n温度: 25.5℃ = 25.5*10 = 255\",\"name\":\"编程数据（周六）\",\"typeSpec\":{\"type\":\"raw\",\"maxlen\":128}},{\"abilityId\":129,\"accessMode\":\"rw\",\"code\":\"prog_data_7\",\"description\":\"BYTE0, 第一段温度,第一段时间,第二段温度,第二段时间,第三段温度,第三段时间,第四段温度,第四段时间；\\n\\nBYTE0 : 1为1天编程模式, ,2为2天编程模式,3为3天,4为7天,目前只有7天.\\n\\n时间：6:30 = 6*60+30;\\n温度: 25.5℃ = 25.5*10 = 255\",\"name\":\"编程数据（周日）\",\"typeSpec\":{\"type\":\"raw\",\"maxlen\":128}},{\"abilityId\":130,\"accessMode\":\"rw\",\"code\":\"water_sca\",\"description\":\"\",\"name\":\"防水垢功能\",\"typeSpec\":{\"type\":\"bool\"}},{\"abilityId\":131,\"accessMode\":\"rw\",\"code\":\"time_auto\",\"description\":\"\",\"name\":\"自动时间\",\"typeSpec\":{\"type\":\"bool\"}},{\"abilityId\":132,\"accessMode\":\"rw\",\"code\":\"time\",\"description\":\"\\t\\n用户可以选择是否自动校准时间，如果选择了开启，则根据网关下发的时间进行显示，如果设置关闭，则用户需要选择一个时间进行保存，这个时间会下发到网关，作为整个网关系统的时间。修改时间精确到分， 显示精确到秒。\",\"name\":\"时间设置\",\"typeSpec\":{\"type\":\"raw\",\"maxlen\":128}},{\"abilityId\":133,\"accessMode\":\"rw\",\"code\":\"external_temperature\",\"description\":\"0=关\\n1=开（获取外部温度指令）\",\"name\":\"外部温度功能\",\"typeSpec\":{\"type\":\"bool\"}},{\"abilityId\":134,\"accessMode\":\"rw\",\"code\":\"external_room_temperature\",\"description\":\"5℃ = 50 , 50℃ = 500\",\"name\":\"外部室温\",\"typeSpec\":{\"type\":\"value\",\"max\":700,\"min\":0,\"scale\":1,\"step\":1,\"unit\":\"℃\"}},{\"abilityId\":135,\"accessMode\":\"wr\",\"code\":\"linkage_temperatures\",\"description\":\"开=打开外部联动温度设备入口\\n关=默认关\\n该DP仅用于云端处理外部其他设备温度联动\",\"name\":\"温度联动\",\"typeSpec\":{\"type\":\"bool\"}}]}]}"
  },
  "success": true,
  "t": 1796763165510,
  "tid": "51b2404af34911f1a889ee3a44764268"
}

{
  "result": {
    "category": "wk",
    "functions": [
      {
        "code": "window_check",
        "desc": "{}",
        "name": "开窗检测",
        "type": "Boolean",
        "values": "{}"
      },
      {
        "code": "frost",
        "desc": "{}",
        "name": "防霜冻功能",
        "type": "Boolean",
        "values": "{}"
      },
      {
        "code": "temp_correction",
        "desc": "{\"unit\":\"\",\"min\":-6,\"max\":6,\"scale\":0,\"step\":1}",
        "name": "温度校准",
        "type": "Integer",
        "values": "{\"unit\":\"\",\"min\":-6,\"max\":6,\"scale\":0,\"step\":1}"
      },
      {
        "code": "child_lock",
        "desc": "{}",
        "name": "童锁",
        "type": "Boolean",
        "values": "{}"
      },
      {
        "code": "switch",
        "desc": "{}",
        "name": "开关",
        "type": "Boolean",
        "values": "{}"
      }
    ],
    "status": [
      {
        "code": "window_check",
        "name": "开窗检测",
        "type": "Boolean",
        "values": "{}"
      },
      {
        "code": "frost",
        "name": "防霜冻功能",
        "type": "Boolean",
        "values": "{}"
      },
      {
        "code": "temp_correction",
        "name": "温度校准",
        "type": "Integer",
        "values": "{\"unit\":\"\",\"min\":-6,\"max\":6,\"scale\":0,\"step\":1}"
      },
      {
        "code": "child_lock",
        "name": "童锁",
        "type": "Boolean",
        "values": "{}"
      },
      {
        "code": "switch",
        "name": "开关",
        "type": "Boolean",
        "values": "{}"
      }
    ]
  },
  "success": true,
  "t": 1796763247937,
  "tid": "82dc1b66f34911f18ee6a232dff6ea1f"
}

{
  "result": {
    "properties": [
      {
        "code": "work_state",
        "custom_name": "",
        "dp_id": 3,
        "time": 1796762561574,
        "type": "enum",
        "value": "standy"
      },
      {
        "code": "window_check",
        "custom_name": "",
        "dp_id": 8,
        "time": 1796762549196,
        "type": "bool",
        "value": true
      },
      {
        "code": "frost",
        "custom_name": "",
        "dp_id": 10,
        "time": 1796762549082,
        "type": "bool",
        "value": true
      },
      {
        "code": "temp_correction",
        "custom_name": "",
        "dp_id": 27,
        "time": 1796762549512,
        "type": "value",
        "value": 0
      },
      {
        "code": "child_lock",
        "custom_name": "",
        "dp_id": 40,
        "time": 1796762548886,
        "type": "bool",
        "value": false
      },
      {
        "code": "switch",
        "custom_name": "",
        "dp_id": 101,
        "time": 1796762545613,
        "type": "bool",
        "value": false
      },
      {
        "code": "current_temp",
        "custom_name": "",
        "dp_id": 102,
        "time": 1796763127237,
        "type": "value",
        "value": 184
      },
      {
        "code": "set_temp",
        "custom_name": "",
        "dp_id": 103,
        "time": 1796762553484,
        "type": "value",
        "value": 200
      },
      {
        "code": "motor_opening",
        "custom_name": "",
        "dp_id": 104,
        "time": 1796762534124,
        "type": "value",
        "value": 0
      },
      {
        "code": "battery_power",
        "custom_name": "",
        "dp_id": 105,
        "time": 1796762546215,
        "type": "bitmap",
        "value": 0
      },
      {
        "code": "a_key_home",
        "custom_name": "",
        "dp_id": 106,
        "time": 1796762546317,
        "type": "bool",
        "value": false
      },
      {
        "code": "prog_mode",
        "custom_name": "",
        "dp_id": 107,
        "time": 1796762534124,
        "type": "raw"
      },
      {
        "code": "prog_switch",
        "custom_name": "",
        "dp_id": 108,
        "time": 1796762546521,
        "type": "bool",
        "value": true
      },
      {
        "code": "prog_data",
        "custom_name": "",
        "dp_id": 109,
        "time": 1796762534124,
        "type": "raw"
      },
      {
        "code": "historical_day_set",
        "custom_name": "",
        "dp_id": 110,
        "time": 1796762547443,
        "type": "raw",
        "value": "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"
      },
      {
        "code": "system_time",
        "custom_name": "",
        "dp_id": 111,
        "time": 1796762534124,
        "type": "raw"
      },
      {
        "code": "historical_week_set",
        "custom_name": "",
        "dp_id": 112,
        "time": 1796762547649,
        "type": "raw",
        "value": "AAAAAAAAAA=="
      },
      {
        "code": "historical_month_set",
        "custom_name": "",
        "dp_id": 113,
        "time": 1796762547784,
        "type": "raw",
        "value": "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=="
      },
      {
        "code": "historical_year_set",
        "custom_name": "",
        "dp_id": 114,
        "time": 1796762547959,
        "type": "raw",
        "value": "AAAAAAAAAAAAAAAA"
      },
      {
        "code": "historical_day_now",
        "custom_name": "",
        "dp_id": 115,
        "time": 1796762546655,
        "type": "raw",
        "value": "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"
      },
      {
        "code": "historical_week_now",
        "custom_name": "",
        "dp_id": 116,
        "time": 1796762546829,
        "type": "raw",
        "value": "AAAAAAAAAA=="
      },
      {
        "code": "historical_month_now",
        "custom_name": "",
        "dp_id": 117,
        "time": 1796762547033,
        "type": "raw",
        "value": "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=="
      },
      {
        "code": "historical_year_now",
        "custom_name": "",
        "dp_id": 118,
        "time": 1796762547239,
        "type": "raw",
        "value": "AAAAAAAAAAAAAAAA"
      },
      {
        "code": "historical_day_pow",
        "custom_name": "",
        "dp_id": 119,
        "time": 1796762548164,
        "type": "raw",
        "value": "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"
      },
      {
        "code": "historical_week_pow",
        "custom_name": "",
        "dp_id": 120,
        "time": 1796762548365,
        "type": "raw",
        "value": "AAAAAAAAAA=="
      },
      {
        "code": "historical_month_pow",
        "custom_name": "",
        "dp_id": 121,
        "time": 1796762548570,
        "type": "raw",
        "value": "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=="
      },
      {
        "code": "historical_year_pow",
        "custom_name": "",
        "dp_id": 122,
        "time": 1796762548697,
        "type": "raw",
        "value": "AAAAAAAAAAAAAAAA"
      },
      {
        "code": "prog_data_1",
        "custom_name": "",
        "dp_id": 123,
        "time": 1796762550207,
        "type": "raw",
        "value": "BAFoAMgB4ACgBDgAyAUoAKA="
      },
      {
        "code": "prog_data_2",
        "custom_name": "",
        "dp_id": 124,
        "time": 1796762550412,
        "type": "raw",
        "value": "BAFoAMgB4ACgBDgAyAUoAKA="
      },
      {
        "code": "prog_data_3",
        "custom_name": "",
        "dp_id": 125,
        "time": 1796762550617,
        "type": "raw",
        "value": "BAFoAMgB4ACgBDgAyAUoAKA="
      },
      {
        "code": "prog_data_4",
        "custom_name": "",
        "dp_id": 126,
        "time": 1796762550748,
        "type": "raw",
        "value": "BAFoAMgB4ACgBDgAyAUoAKA="
      },
      {
        "code": "prog_data_5",
        "custom_name": "",
        "dp_id": 127,
        "time": 1796762550933,
        "type": "raw",
        "value": "BAFoAMgB4ACgBDgAyAUoAKA="
      },
      {
        "code": "prog_data_6",
        "custom_name": "",
        "dp_id": 128,
        "time": 1796762551129,
        "type": "raw",
        "value": "BAFoAMgB4ACgBDgAyAUoAKA="
      },
      {
        "code": "prog_data_7",
        "custom_name": "",
        "dp_id": 129,
        "time": 1796762551334,
        "type": "raw",
        "value": "BAFoAMgB4ACgBDgAyAUoAKA="
      },
      {
        "code": "water_sca",
        "custom_name": "",
        "dp_id": 130,
        "time": 1796762549389,
        "type": "bool",
        "value": true
      },
      {
        "code": "time_auto",
        "custom_name": "",
        "dp_id": 131,
        "time": 1796762549696,
        "type": "bool",
        "value": true
      },
      {
        "code": "time",
        "custom_name": "",
        "dp_id": 132,
        "time": 1796762833145,
        "type": "raw",
        "value": "ARoMCBUvDAI="
      },
      {
        "code": "external_temperature",
        "custom_name": "",
        "dp_id": 133,
        "time": 1796762549900,
        "type": "bool",
        "value": false
      },
      {
        "code": "external_room_temperature",
        "custom_name": "",
        "dp_id": 134,
        "time": 1796762534124,
        "type": "value",
        "value": 0
      },
      {
        "code": "linkage_temperatures",
        "custom_name": "",
        "dp_id": 135,
        "time": 1796762534124,
        "type": "bool",
        "value": false
      }
    ]
  },
  "success": true,
  "t": 1796763283625,
  "tid": "98255064f34911f1a889ee3a44764268"
}