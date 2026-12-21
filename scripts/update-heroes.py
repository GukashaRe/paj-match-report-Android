#!/usr/bin/env python3
"""从网易式神数据接口的 JSON 重新生成 app/src/main/java/com/gukashare/pajlog/parse/Heroes.kt。

用法：
  1. 下载 https://comp-sync.webapp.163.com/g78_hero/free_convey 保存为 free_convey.json
  2. python scripts/update-heroes.py free_convey.json

只使用每个式神对象的 `式神ID` 与 `式神名称` 字段。
"""
import io
import json
import sys
from pathlib import Path

if len(sys.argv) < 2:
    print(__doc__)
    sys.exit(1)

src = Path(sys.argv[1])
root = Path(__file__).resolve().parent.parent
dst = root / 'app/src/main/java/com/gukashare/pajlog/parse/Heroes.kt'

j = json.loads(src.read_text(encoding='utf-8'))
data = j['data']
pairs = sorted((int(obj['式神ID']), str(obj.get('式神名称') or nm)) for nm, obj in data.items())
assert len(pairs) == len({h for h, _ in pairs}), 'duplicate hero ids'

lines = [
    'package com.gukashare.pajlog.parse',
    '',
    '/**',
    ' * 式神 ID → 中文名称 的离线映射（游戏日志里的 hero_id 就是这套数字）。',
    ' *',
    ' * 数据来源：网易官方式神数据接口',
    ' *   https://comp-sync.webapp.163.com/g78_hero/free_convey',
    ' * 只取 JSON 里每个式神对象的 `式神ID` 与 `式神名称` 两个字段，',
    f' * 共 {len(pairs)} 位式神（式神ID {pairs[0][0]}–{pairs[-1][0]}）。不依赖网络，运行时只是查表。',
    ' *',
    ' * 若将来游戏新增式神导致 ID 查不到：界面会退回显示原始数字 ID；',
    ' * 可用 scripts/update-heroes.py 从上面的接口重新生成本文件。',
    ' * 该数据仅用于游戏内容展示（英雄/Ban 名称），版权归网易所有。',
    ' */',
    'object HeroNames {',
    '',
    '    private val NAMES: Map<Int, String> = mapOf(',
]
for hid, name in pairs:
    lines.append(f'        {hid} to {json.dumps(name, ensure_ascii=False)},')
lines += [
    '    )',
    '',
    '    /** 式神数量（自检数据完整性） */',
    '    val size: Int get() = NAMES.size',
    '',
    '    /** 式神 ID → 名称；未知或非数字返回 null */',
    '    fun name(id: String?): String? = id?.trim()?.toIntOrNull()?.let { NAMES[it] }',
    '',
    '    /** 报表/卡片用：优先「中文名（ID）」，未知则原样显示数字，空显示 — */',
    '    fun display(id: String?): String {',
    '        if (id.isNullOrBlank()) return "—"',
    '        val n = name(id)',
    '        return if (n != null) "$n（$id）" else id',
    '    }',
    '',
    '    /** 紧凑显示（如 Ban 列表）：只返回中文名，未知则原数字 */',
    '    fun short(id: String?): String = name(id) ?: (id?.takeIf { it.isNotBlank() } ?: "—")',
    '}',
    '',
]
dst.write_text('\n'.join(lines), encoding='utf-8', newline='\n')
print(f'wrote {dst} ({len(pairs)} heroes)')
