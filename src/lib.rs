//! Each line describes a row of native controls. Contact data is never parsed as actions.
#![cfg_attr(not(target_os = "android"), allow(dead_code))]
use std::fmt::Write;
#[derive(Default)]
struct Model {
    tab: usize,
    digits: String,
    query: String,
    filter: usize,
    tones: bool,
    last: String,
}
fn number(s: &str) -> String {
    s.chars()
        .filter(|c| c.is_ascii_digit() || "+*#,;".contains(*c))
        .take(100)
        .collect()
}
fn digits_only(s: &str) -> String {
    s.chars().filter(|c| c.is_ascii_digit()).collect()
}
fn t9_digits(s: &str) -> String {
    s.chars()
        .filter_map(|c| match c.to_ascii_lowercase() {
            'a'..='c' => Some('2'),
            'd'..='f' => Some('3'),
            'g'..='i' => Some('4'),
            'j'..='l' => Some('5'),
            'm'..='o' => Some('6'),
            'p'..='s' => Some('7'),
            't'..='v' => Some('8'),
            'w'..='z' => Some('9'),
            _ => None,
        })
        .collect()
}
fn match_contact<'a>(typed: &str, lines: impl Iterator<Item = &'a str>) -> Option<(String, String, String, bool)> {
    let q = digits_only(typed);
    if q.is_empty() {
        return None;
    }
    let mut partial_num: Option<(String, String, String, bool)> = None;
    let mut national = None;
    let mut ambiguous = false;
    let typed_number = number(typed);
    let mut partial_t9: Option<(String, String, String, bool)> = None;
    for row in lines {
        let v: Vec<_> = row.split('\t').collect();
        if v.len() < 5 || v[0] != "C" {
            continue;
        }
        let cn = digits_only(v[2]);
        if !cn.is_empty() {
            let dial = number(v[2]);
            if dial == typed_number {
                return Some((clean(v[1]), dial, clean(v.get(5).unwrap_or(&"")), true));
            }
            if let (Some(a), Some(b)) = (indian_number(&typed_number), indian_number(&dial)) {
                if a == b {
                    ambiguous |= national.is_some();
                    national = Some((clean(v[1]), dial, clean(v.get(5).unwrap_or(&"")), true));
                }
            }
            if partial_num.is_none() && q.len() >= 2 && cn.contains(&q) {
                partial_num = Some((clean(v[1]), number(v[2]), clean(v.get(5).unwrap_or(&"")), false));
            }
        }
        if partial_t9.is_none() && q.len() >= 2 {
            let name = clean(v[1]);
            let word_match = name.split_whitespace().any(|w| t9_digits(w).starts_with(&q));
            let full = t9_digits(&name);
            if word_match || full.starts_with(&q) || full.contains(&q) {
                partial_t9 = Some((name, number(v[2]), clean(v.get(5).unwrap_or(&"")), false));
            }
        }
    }
    if !ambiguous && national.is_some() { return national; }
    partial_num.or(partial_t9)
}
fn match_contacts<'a>(
    typed: &str,
    lines: impl Iterator<Item = &'a str>,
    limit: usize,
) -> Vec<(String, String, String, bool)> {
    let q = digits_only(typed);
    if q.is_empty() || limit == 0 {
        return Vec::new();
    }
    let typed_number = number(typed);
    let mut ranked: Vec<(u8, String, String, String, bool)> = Vec::new();
    for row in lines {
        let v: Vec<_> = row.split('\t').collect();
        if v.len() < 5 || v[0] != "C" {
            continue;
        }
        let name = clean(v[1]);
        let dial = number(v[2]);
        let key = clean(v.get(5).unwrap_or(&""));
        let cn = digits_only(v[2]);
        let full_t9 = t9_digits(&name);
        let rank = if !cn.is_empty() && dial == typed_number {
            Some((0u8, true))
        } else if !cn.is_empty()
            && indian_number(&typed_number).is_some()
            && indian_number(&typed_number) == indian_number(&dial)
        {
            Some((1u8, true))
        } else if full_t9.starts_with(&q) {
            Some((2u8, false))
        } else if name.split_whitespace().any(|w| t9_digits(w).starts_with(&q)) {
            Some((3u8, false))
        } else if q.len() >= 2 && !cn.is_empty() && cn.contains(&q) {
            Some((4u8, false))
        } else if q.len() >= 2 && full_t9.contains(&q) {
            Some((5u8, false))
        } else {
            None
        };
        if let Some((r, exact)) = rank {
            ranked.push((r, name, dial, key, exact));
        }
    }
    ranked.sort_by(|a, b| {
        a.0.cmp(&b.0)
            .then_with(|| a.1.to_lowercase().cmp(&b.1.to_lowercase()))
            .then_with(|| a.2.cmp(&b.2))
    });
    let mut seen: std::collections::HashSet<(String, String)> = std::collections::HashSet::new();
    let mut out = Vec::new();
    for (_, name, dial, key, exact) in ranked {
        if seen.insert((name.to_lowercase(), dial.clone())) {
            out.push((name, dial, key, exact));
            if out.len() >= limit {
                break;
            }
        }
    }
    out
}
fn indian_number(s: &str) -> Option<&str> {
    let local = s.strip_prefix("+91").or_else(|| s.strip_prefix("0091"))
        .or_else(|| s.strip_prefix('0')).unwrap_or(s);
    (local.len() == 10 && !local.starts_with('0') && local.bytes().all(|b| b.is_ascii_digit())).then_some(local)
}
fn clean(s: &str) -> String {
    s.replace(['\n', '\r', '\t', '|'], " ")
}
// Android Call.STATE_* values. A waiting call takes precedence over an active one.
fn priority(state: i32) -> i32 {
    match state {
        2 => 5,
        1 | 9 | 8 | 12 => 4,
        4 => 3,
        3 => 2,
        7 | 10 => 0,
        _ => 1,
    }
}
impl Model {
    fn event(&mut self, e: &str) -> String {
        let (cmd, arg) = e.split_once(':').unwrap_or((e, ""));
        match cmd {
            "tab" => self.tab = arg.parse::<usize>().unwrap_or(0).min(3),
            "prefill" => {
                self.tab = 2;
                self.digits = number(arg)
            }
            "key" => {
                if self.digits.len() < 100 {
                    self.digits.push_str(&number(arg))
                }
            }
            "del" => {
                self.digits.pop();
            }
            "set" => self.digits = number(arg),
            "clear" => self.digits.clear(),
            "search" => self.query = arg.to_lowercase(),
            "filter" => self.filter = arg.parse::<usize>().unwrap_or(1).min(2),
            "tones" => self.tones = !self.tones,
            "showtones" => self.tones = true,
            "idle" => self.tones = false,
            "dial" => {
                if self.digits.is_empty() {
                    self.digits = self.last.clone()
                } else {
                    return format!("call:{}", self.digits);
                }
            }
            "placed" => {
                self.last = number(arg);
                self.digits.clear()
            }
            _ => return e.to_owned(),
        }
        String::new()
    }
    fn screen(&self, data: &str) -> String {
        let mut out = String::new();
        let mut lines = data.lines();
        let status = lines.next().unwrap_or("");
        let mut fields = status.split('\t');
        let mode = fields.next().unwrap_or("");
        let name = clean(fields.next().unwrap_or(""));
        let flags = fields.next().unwrap_or("");
        let held_name = clean(fields.next().unwrap_or(""));
        if mode != "idle" {
            writeln!(out, "caller\t{name}\ncaption\t{mode}").unwrap();
            if mode != "Incoming call" && flags.contains('w') && !held_name.is_empty() {
                writeln!(out, "held\t{held_name}\tswap").unwrap();
            } else if mode != "Incoming call" && flags.contains('b') && !held_name.is_empty() {
                writeln!(out, "caption\tOn hold · {held_name}").unwrap();
            }
            out.push_str("space\n");
            if mode == "Connected" {
                out.push_str("record\n");
            }
            if mode == "Incoming call" {
                out.push_str("incoming\n");
                if !flags.is_empty() {
                    writeln!(out,"waiting\t{flags}\t{held_name}").unwrap();
                }
            } else if self.tones {
                pad(&mut out, "tone");
                out.push_str("control\tHide\ttones|control\tEnd\tend|gap\t \n");
            } else {
                let audio = if flags.contains('s') {
                    "Speaker"
                } else {
                    "Audio"
                };
                let middle = if mode == "Choose SIM" {
                    "Line\tsim"
                } else if mode == "On hold" && flags.contains('h') {
                    "Resume\thold"
                } else if mode == "On hold" {
                    "Resume\tdisabled"
                } else if flags.contains('h') {
                    "Hold\thold"
                } else {
                    "Hold\tdisabled"
                };
                let mute = if flags.contains('m') {
                    "Unmute"
                } else {
                    "Mute"
                };
                writeln!(
                    out,
                    "control\t{audio}\taudio|control\t{middle}|control\t{mute}\tmute"
                )
                .unwrap();
                out.push_str("control\tMore\tmore|control\tEnd\tend|control\tKeypad\ttones\n");
            }
            out.push_str("foot\n");
            return out;
        }
        let tabs = ["Calls", "Contacts", "Keypad", "Search"];
        if flags.contains('I') {
            out.push_str("link\tIncoming call · View options\tshowincoming\n")
        } else if flags.contains('a') {
            out.push_str("link\tReturn to call\treturncall\n")
        } else if !flags.contains('d') {
            out.push_str("link\tSet as default phone\trole\n")
        } else if !flags.contains('n') {
            out.push_str("link\tEnable call alerts\talerts\n")
        } else if !flags.contains('f') {
            out.push_str("link\tAllow lock screen calls\tfull\n")
        }
        if self.tab == 2 {
            writeln!(out, "center\t{}", self.digits).unwrap();
            if self.digits.is_empty() {
                out.push_str("caption\t \n");
            } else {
                let matches = match_contacts(&self.digits, lines.clone(), 12);
                if matches.is_empty() {
                    out.push_str("link\tAdd to Contacts\tadd\n");
                } else {
                    for (cname, cnum, ckey, exact) in matches {
                        writeln!(
                            out,
                            "match\t{cname}\t{cnum}\t{}\t{ckey}",
                            if exact { "1" } else { "0" }
                        )
                        .unwrap();
                    }
                }
            }
            pad(&mut out, "key");
            out.push_str("blank\t |green\tCall\tdial|erase\t⌫\tdel\n");
        } else {
            writeln!(
                out,
                "title\t{}{}",
                if self.tab == 0 {
                    ["Calls", "Missed", "Unknown"][self.filter]
                } else {
                    tabs[self.tab]
                },
                match self.tab {
                    0 => [
                        "|pill\tCalls\tmenu",
                        "|pill\tMissed\tmenu",
                        "|pill\tUnknown\tmenu"
                    ][self.filter],
                    1 => "|pill\t＋\tadd",
                    _ => "",
                }
            )
            .unwrap();
            if self.tab == 3 {
                out.push_str("input\n")
            }
            out.push_str("list\n");
            let phone_query = if self.query.chars().all(|c| c.is_ascii_digit() || c.is_whitespace() || "+*#,;().-".contains(c)) {
                number(&self.query)
            } else { String::new() };
            for (kind, label, perm) in [
                ("F", "Favorites", 'p'),
                ("R", "Recents", 'r'),
                ("C", "Contacts", 'p'),
            ] {
                if !matches!((self.tab, kind), (0, "F" | "R") | (1, "C") | (3, "C" | "R"))
                    || self.filter != 0 && self.tab == 0 && kind == "F"
                {
                    continue;
                }
                if !flags.contains(perm) {
                    if kind != "F" {
                        writeln!(out, "link\tAllow {label}\tperm:{perm}").unwrap()
                    }
                    continue;
                }
                let mut count = 0;
                if self.tab == 1 && kind == "C" {
                    let mut contacts: Vec<(char, String, String, String)> = Vec::new();
                    for row in lines.clone() {
                        let v: Vec<_> = row.split('\t').collect();
                        if v.len() < 5 || v[0] != "C" {
                            continue;
                        }
                        let text = clean(v[1]);
                        let ch = text
                            .chars()
                            .next()
                            .map(|c| c.to_ascii_uppercase())
                            .filter(|c| c.is_ascii_uppercase())
                            .unwrap_or('#');
                        contacts.push((ch, text, number(v[2]), clean(v.get(5).unwrap_or(&""))));
                    }
                    contacts.sort_by(|a, b| {
                        (a.0 == '#')
                            .cmp(&(b.0 == '#'))
                            .then_with(|| a.0.cmp(&b.0))
                            .then_with(|| a.1.to_lowercase().cmp(&b.1.to_lowercase()))
                    });
                    let mut last_letter: Option<char> = None;
                    for (ch, text, n, key) in contacts {
                        if last_letter != Some(ch) {
                            writeln!(out, "alpha\t{ch}").unwrap();
                            last_letter = Some(ch);
                        }
                        writeln!(out, "contact\t{text}\t{n}\t{n}\t{key}").unwrap();
                        count += 1;
                    }
                    if count == 0 {
                        writeln!(out, "caption\tNo matching {}", label.to_lowercase()).unwrap();
                    }
                    continue;
                }
                let mut pending: Option<(String, String, String, String, String, String, String, bool, usize, String)> = None;
                for row in lines.clone() {
                    let v: Vec<_> = row.split('\t').collect();
                    if v.len() < 5
                        || v[0] != kind
                        || self.tab == 0
                            && ((self.filter == 1 && v[3] != "3")
                                || (self.filter == 2 && v[1] != v[2] && !v[2].is_empty()))
                    {
                        continue;
                    }
                    let n = number(v[2]);
                    let text = clean(v[1]);
                    if self.tab == 3
                        && !text.to_lowercase().contains(&self.query)
                        && (phone_query.is_empty() || !n.contains(&phone_query))
                    {
                        continue;
                    }
                    if count == 0 {
                        writeln!(out, "section\t{label}").unwrap()
                    }
                    if kind == "F" {
                        if count == 0 {
                            out.push_str("favorites");
                        }
                        write!(
                            out,
                            "|favorite\t{text}\t{n}\t\t{}",
                            clean(v.get(5).unwrap_or(&""))
                        )
                        .unwrap();
                        count += 1;
                        if count == 20 {
                            break;
                        }
                        continue;
                    }
                    let style = if kind == "C" {
                        "contact"
                    } else if v[3] == "3" {
                        "miss"
                    } else {
                        "person"
                    };
                    let dir = match v[3] {
                        "1" => "↙  ",
                        "2" => "↗  ",
                        "3" => "Missed  ",
                        _ => "",
                    };
                    let time = clean(v[4]);
                    let key = clean(v.get(5).unwrap_or(&""));
                    if kind == "R" {
                        // Strip presentation formatting only. Dial prefixes, service
                        // codes and post-dial sequences can identify different calls.
                        let caller_id: String = v[2].chars()
                            .filter(|c| !c.is_whitespace() && !"-().".contains(*c))
                            .collect();
                        let missed = v[3] == "3";
                        if let Some(ref mut p) = pending {
                            if !caller_id.is_empty() && p.6 == caller_id && p.7 == missed {
                                p.8 += 1;
                                if !key.is_empty() {
                                    if !p.9.is_empty() {
                                        p.9.push(',');
                                    }
                                    p.9.push_str(&key);
                                }
                                continue;
                            }
                            let cstr = if p.8 > 1 { p.8.to_string() } else { String::new() };
                            writeln!(out, "{}\t{}\t{}\t{}{}\t\t{}\t{}", p.0, p.1, p.2, p.3, p.4, cstr, p.9).unwrap();
                        }
                        pending = Some((style.to_owned(), text, n, dir.to_owned(), time, String::new(), caller_id, missed, 1, key));
                        count += 1;
                        continue;
                    }
                    writeln!(out, "{style}\t{text}\t{n}\t{dir}{time}\t{key}").unwrap();
                    count += 1;
                }
                if let Some(p) = pending {
                    let cstr = if p.8 > 1 { p.8.to_string() } else { String::new() };
                    writeln!(out, "{}\t{}\t{}\t{}{}\t\t{}\t{}", p.0, p.1, p.2, p.3, p.4, cstr, p.9).unwrap();
                }
                if kind == "F" && count > 0 {
                    out.push('\n');
                }
                if count == 0 && kind != "F" {
                    writeln!(out, "caption\tNo matching {}", label.to_lowercase()).unwrap()
                }
            }
            out.push_str("stop\n")
        }
        for (i, t) in tabs.iter().enumerate() {
            if i > 0 {
                out.push('|')
            }
            write!(
                out,
                "{}\t{t}\ttab:{i}",
                if i == self.tab { "selected" } else { "tab" }
            )
            .unwrap()
        }
        out
    }
}
fn pad(out: &mut String, action: &str) {
    for row in ["123", "456", "789", "*0#"] {
        for (i, c) in row.chars().enumerate() {
            if i > 0 {
                out.push('|')
            }
            let letters = c
                .to_digit(10)
                .map(|d| {
                    [
                        "+", "", "ABC", "DEF", "GHI", "JKL", "MNO", "PQRS", "TUV", "WXYZ",
                    ][d as usize]
                })
                .unwrap_or("");
            write!(out, "digit\t{c}\t{action}:{c}\t{letters}").unwrap()
        }
        out.push('\n')
    }
}
#[cfg(target_os = "android")]
mod android {
    use super::*;
    use jni::{
        objects::{JClass, JString},
        sys::jstring,
        JNIEnv,
    };
    use std::sync::{LazyLock, Mutex};
    static STATE: LazyLock<Mutex<Model>> = LazyLock::new(Default::default);
    #[no_mangle]
    pub extern "system" fn Java_dev_ad_phone_Core_run(
        mut env: JNIEnv,
        _: JClass,
        op: i32,
        input: JString,
    ) -> jstring {
        let s: String = env.get_string(&input).unwrap().into();
        let mut model = STATE.lock().unwrap();
        let result = match op {
            0 => model.event(&s),
            1 => model.screen(&s),
            3 => include_str!("glass.agsl").into(),
            _ => s
                .split(',')
                .enumerate()
                .filter_map(|(i, x)| Some((priority(x.parse().ok()?), i)))
                .filter(|x| x.0 > 0)
                .max()
                .map_or("-1".into(), |x| x.1.to_string()),
        };
        env.new_string(result).unwrap().into_raw()
    }
}
#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn external_dial_needs_confirmation() {
        let mut m = Model::default();
        assert_eq!(m.event("prefill:+1 (23) #"), "");
        assert_eq!(m.event("dial"), "call:+123#");
        m.event("placed:+123#");
        assert_eq!(m.event("dial"), "");
        assert_eq!(m.digits, "+123#")
    }
    #[test]
    fn preserve_post_dial_digits() {
        let mut m = Model::default();
        m.event("prefill:5550100;42");
        assert_eq!(m.event("dial"), "call:5550100;42");
        m.event("tab:0");
        let screen = m.screen("idle\t\tdnfrp\nR\tAlex\t5550100,,42\t1\tToday\t1");
        assert!(screen.contains("person\tAlex\t5550100,,42\t"));
    }
    #[test]
    fn call_waiting() {
        assert!(priority(2) > priority(4) && priority(4) > priority(3) && priority(3) > priority(7))
    }
    #[test]
    fn formatted_search_matches_contacts_and_recents() {
        let mut m = Model::default();
        m.event("tab:3");
        m.event("search:98765 43210");
        let data = "idle\t\tdnfrp\nC\tAlex\t+91 9876543210\t0\t\tk\nR\tAlex\t98765-43210\t1\tNow\t1";
        let screen = m.screen(data);
        assert!(screen.contains("contact\tAlex") && screen.contains("person\tAlex"));
        m.event("search:unknown 98765");
        assert!(!m.screen(data).contains("Alex"));
    }
    #[test]
    fn missed_filter() {
        let mut m = Model::default();
        m.event("filter");
        let s = m.screen("idle\t\tdnfrp\nR\tAnn\t123\t3\tToday\nR\tSam\t222\t1\tToday");
        assert!(s.contains("Ann") && !s.contains("Sam"))
    }
    #[test]
    fn keypad_matches_contact() {
        let mut m = Model::default();
        m.event("tab:2");
        let data = "idle\t\tdnfrp\nC\tMom\t+1 555-0199\t0\t+1 555-0199\tkey1\nC\tAlex\t9876543210\t0\t9876543210\tkey2";
        m.event("set:5550199");
        assert!(m.screen(data).contains("match\tMom\t+15550199\t0\tkey1"));
        m.event("set:9876");
        assert!(m.screen(data).contains("match\tAlex\t9876543210\t0\tkey2"));
        m.event("set:111");
        assert!(m.screen(data).contains("link\tAdd to Contacts\tadd"));
    }
    #[test]
    fn exact_dial_string_beats_suffix_and_country_variants() {
        let data = "C\tSuffix\t6543210\t0\t\t1\nC\tIntl\t+919876543210\t0\t\t2\nC\tLocal\t9876543210\t0\t\t3";
        assert_eq!(match_contact("9876543210", data.lines()).unwrap().0, "Local");
        assert!(!match_contact("9876543210", data.lines().take(1)).is_some_and(|m| m.3));
        assert_eq!(match_contact("09876543210", data.lines().take(2)).unwrap().0, "Intl");
        assert!(!match_contact("*9876543210#", data.lines()).is_some_and(|m| m.3));
    }
    #[test]
    fn set_digits_event() {
        let mut m = Model::default();
        m.event("set:+1 (555) 123#");
        assert_eq!(m.digits, "+1555123#");
    }
    #[test]
    fn grouped_recents() {
        let m = Model::default();
        let data = "idle\t\tdnfrp\nR\tMom\t5551234\t1\tNow\t10\nR\tMom\t5551234\t2\t5m\t9\nR\tMom\t5551234\t1\t10m\t8\nR\tMom\t5551234\t3\t1h\t7";
        let s = m.screen(data);
        assert!(s.contains("person\tMom\t5551234\t↙  Now\t\t3\t10,9,8"));
        assert!(s.contains("miss\tMom\t5551234\tMissed  1h\t\t\t7"));
    }
    #[test]
    fn grouping_preserves_dial_identity_and_private_rows() {
        let m = Model::default();
        let mut data = String::from("idle\t\tdnfrp\n");
        for (i, n) in ["123", "+123", "*123#", "123,4", "1234", "", "", "55-50", "5550"].iter().enumerate() {
            writeln!(data, "R\tCaller\t{n}\t1\tNow\t{i}").unwrap();
        }
        let screen = m.screen(&data);
        let ids: Vec<_> = screen.lines().filter(|l| l.starts_with("person\t"))
            .map(|l| l.rsplit('\t').next().unwrap()).collect();
        assert_eq!(ids, ["0","1","2","3","4","5","6","7,8"]);
    }
    #[test]
    fn keypad_t9_match() {
        let mut m = Model::default();
        m.event("tab:2");
        let data = "idle\t\tdnfrp\nC\tMom\t+1 555-0199\t0\t+1 555-0199\tkey1\nC\tAlex\t9876543210\t0\t9876543210\tkey2";
        m.event("set:666");
        assert!(m.screen(data).contains("match\tMom\t+15550199\t0\tkey1"));
        m.event("set:2539");
        assert!(m.screen(data).contains("match\tAlex\t9876543210\t0\tkey2"));
    }
    #[test]
    fn keypad_multi_t9_matches() {
        let mut m = Model::default();
        m.event("tab:2");
        let data = "idle\t\tdnfrp\nC\tAlfric\t9715298901\t0\t\tk4\nC\tAjmal\t8870873656\t0\t\tk1\nC\tAlex\t7550302117\t0\t\tk3\nC\tAkash\t9442445812\t0\t\tk2\nC\tAllen Ajith\t6385392323\t0\t\tk5";
        m.event("set:25");
        let s = m.screen(data);
        let names: Vec<_> = s.lines().filter(|l| l.starts_with("match\t")).map(|l| l.split('\t').nth(1).unwrap()).collect();
        assert_eq!(names, ["Ajmal", "Akash", "Alex", "Alfric", "Allen Ajith"]);
        m.event("set:25536");
        let s2 = m.screen(data);
        let names2: Vec<_> = s2.lines().filter(|l| l.starts_with("match\t")).map(|l| l.split('\t').nth(1).unwrap()).collect();
        assert_eq!(names2, ["Allen Ajith"]);
    }
    #[test]
    fn contacts_alpha_headers() {
        let mut m = Model::default();
        m.event("tab:1");
        let data = "idle\t\tdnfrp\nC\t911\t911\t0\t911\tk4\nC\tMom\t333\t0\t333\tk3\nC\tAnn\t222\t0\t222\tk2\nC\tAlex\t111\t0\t111\tk1";
        let s = m.screen(data);
        let idx_a = s.find("alpha\tA\ncontact\tAlex").unwrap();
        let idx_m = s.find("alpha\tM\ncontact\tMom").unwrap();
        let idx_hash = s.find("alpha\t#\ncontact\t911").unwrap();
        assert!(idx_a < idx_m && idx_m < idx_hash);
        assert!(!s.contains("section\tContacts"));
    }
    #[test]
    fn compact_ringing_preserves_keypad_and_permissions() {
        let mut m=Model::default();
        m.event("prefill:5550100");
        let s=m.screen("idle\t\tdnfI\n");
        assert!(s.contains("showincoming") && s.contains("center\t5550100"));
        m.event("tab:0");
        assert!(!m.screen("idle\t\tdnfI\nR\tAlex\t5550100\t1\tToday\t1").contains("Alex"));
    }
    #[test]
    fn add_call_opens_an_empty_keypad_without_dialing() {
        let mut m=Model::default();
        m.event("set:5550100");
        assert_eq!(m.event("prefill:"),"");
        let screen=m.screen("idle\t\tdnfrpa\n");
        assert!(screen.starts_with("link\tReturn to call\treturncall\n"));
        assert!(screen.contains("center\t\n") && screen.contains("digit\t1\tkey:1"));
    }
    #[test]
    fn telecom_keypad_requests_are_idempotent() {
        let mut m = Model::default();
        for _ in 0..2 {
            m.event("showtones");
            assert!(m.screen("Connected\tAlex\th").contains("Hide\ttones"));
        }
        m.event("idle");
        assert!(m.screen("Connected\tAlex\th").contains("Keypad\ttones"));
    }
    #[test]
    fn record_only_on_connected_calls() {
        let mut m = Model::default();
        for mode in ["Incoming call", "Calling…", "On hold", "Choose SIM"] {
            assert!(!m.screen(&format!("{mode}\tAlex\t")).contains("record\n"));
        }
        assert!(m.screen("Connected\tAlex\t").contains("record\n"));
        m.tones = true;
        assert!(m.screen("Connected\tAlex\t").contains("record\n"));
    }
    #[test]
    fn hold_controls_require_a_live_capability() {
        let m = Model::default();
        assert!(m.screen("Connected\tAlex\th").contains("Hold\thold"));
        assert!(m.screen("On hold\tAlex\th").contains("Resume\thold"));
        assert!(m.screen("On hold\tAlex\t").contains("Resume\tdisabled"));
    }
    #[test]
    fn held_call_banner() {
        let m = Model::default();
        let with_held = m.screen("Connected\tMom\thw\tAlex");
        assert!(with_held.contains("held\tAlex\tswap"));
        let busy = m.screen("Connected\tMom\tb\tAlex");
        assert!(busy.contains("On hold · Alex") && !busy.contains("swap"));
        let without_held = m.screen("Connected\tMom\th\t");
        assert!(!without_held.contains("held\t"));
    }
}
