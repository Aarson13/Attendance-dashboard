/* sample-data.js - the demo dataset behind Settings → "Load sample data".
 * It is generated from the same engine the app uses (AD.Calc) so the demo exercises real
 * scheduling: holidays and exam windows from a generic sample college calendar, swapped timetable
 * days, labs counting once, cancellations and medical leave.
 */
(function (global) {
  'use strict';
  const Store = global.AD && global.AD.Store;
  const Calc = global.AD && global.AD.Calc;

  const SUBJECTS = [
    { name: 'Data Structures and Algorithms', code: 'CS2001', credits: 4, faculty: 'Dr. Anitha Rao', bias: 0.9 },
    { name: 'Discrete Mathematics', code: 'MA2002', credits: 3, faculty: 'Dr. S. Nair', bias: 0.7 },
    { name: 'Digital Design', code: 'EC2003', credits: 3, faculty: 'Dr. K. Iyer', bias: 0.79 },
    { name: 'Object Oriented Programming', code: 'CS2004', credits: 3, faculty: 'Prof. R. Menon', bias: 0.95 },
    { name: 'Database Systems', code: 'CS2005', credits: 4, faculty: 'Dr. P. Shetty', bias: 0.86 },
    { name: 'DSA Lab', code: 'CS2001L', credits: 1, faculty: 'Dr. Anitha Rao', bias: 1 },
    { name: 'DBMS Lab', code: 'CS2005L', credits: 1, faculty: 'Dr. P. Shetty', bias: 0.92 },
  ];

  // day -> { periodId: [subjectCode, isLab] }
  const GRID = {
    1: { p1: ['CS2001'], p2: ['MA2002'], p3: ['CS2005'], p4: ['CS2004'] },
    2: { p1: ['CS2001'], p2: ['EC2003'], p3: ['CS2005'], p5: ['CS2001L', true] },
    3: { p1: ['MA2002'], p2: ['CS2001'], p4: ['CS2004'], p5: ['CS2005L', true] },
    4: { p1: ['EC2003'], p2: ['CS2005'], p3: ['MA2002'], p4: ['CS2004'] },
    5: { p1: ['CS2001'], p2: ['EC2003'], p4: ['CS2005'], p5: ['CS2001L', true] },
    6: { p2: ['MA2002'], p3: ['EC2003'] },
  };

  /** Deterministic 0..1 hash so the demo marks the same way every time it is loaded. */
  function roll(key) {
    let h = 2166136261;
    for (let i = 0; i < key.length; i++) {
      h ^= key.charCodeAt(i);
      h = Math.imul(h, 16777619);
    }
    return ((h >>> 0) % 10000) / 10000;
  }

  // A generic college calendar used only by the in-memory demo. Real users upload their own.
  const SAMPLE_CALENDAR_ENTRIES = [
    { type: 'holiday', start: '2026-08-15', title: 'Independence Day' },
    { type: 'holiday', start: '2026-08-28', title: 'Raksha Bandhan' },
    { type: 'holiday', start: '2026-09-04', title: 'Janmashtami' },
    { type: 'working-swap', start: '2026-09-10', swapDay: 6, title: 'Swapped timetable day' },
    { type: 'exam', start: '2026-09-18', end: '2026-09-25', title: 'Mid-semester exams' },
    { type: 'holiday', start: '2026-10-02', title: 'Gandhi Jayanti' },
    { type: 'working-swap', start: '2026-10-14', swapDay: 6, title: 'Swapped timetable day' },
    { type: 'holiday', start: '2026-10-20', title: 'Dussehra' },
    { type: 'holiday', start: '2026-11-08', title: 'Diwali' },
    { type: 'holiday', start: '2026-11-09', title: 'Govardhan Puja' },
    { type: 'holiday', start: '2026-11-11', title: 'Bhai Dooj' },
    { type: 'exam', start: '2026-11-18', end: '2026-12-02', title: 'End-semester exams' },
    { type: 'holiday', start: '2026-12-25', title: 'Christmas' },
    { type: 'holiday', start: '2027-01-14', title: 'Makar Sankranti' },
    { type: 'holiday', start: '2027-01-26', title: 'Republic Day' },
    { type: 'holiday', start: '2027-03-22', title: 'Holi' },
  ];

  function sampleCalendar() {
    const source = { id: Store.uid('src'), title: 'Sample college calendar', url: '', fetchedAt: '2026-07-23', kind: 'sample' };
    const entries = SAMPLE_CALENDAR_ENTRIES.map((e) => ({
      id: Store.uid('cal'),
      type: e.type,
      start: e.start,
      end: e.end || e.start,
      title: e.title,
      swapDay: e.swapDay || null,
      sourceId: source.id,
    }));
    return {
      sources: [source],
      entries,
      semester: { name: 'Odd semester 2026', start: '2026-07-23', end: '2026-11-13' },
    };
  }

  /** True for a dataset built by Sample.build, including copies saved by an older version. */
  function isDemo(data) {
    if (!data || typeof data !== 'object') return false;
    if (data.demo === true) return true;
    const subjects = Array.isArray(data.subjects) ? data.subjects : [];
    if (subjects.length !== SUBJECTS.length) return false;
    return SUBJECTS.every((sample) => subjects.some((s) => s && s.code === sample.code && s.name === sample.name));
  }

  function build(todayStr) {
    const data = Store.defaults();
    data.demo = true;
    const cal = sampleCalendar();
    data.settings.semester = {
      name: cal.semester.name,
      start: cal.semester.start,
      end: cal.semester.end,
    };
    data.settings.theme = 'dark';
    data.calendar.sources = cal.sources;
    data.calendar.entries = cal.entries;

    const byCode = {};
    data.subjects = SUBJECTS.map((s) => {
      const sub = { id: Store.uid('sub'), name: s.name, code: s.code, credits: s.credits, faculty: s.faculty, color: '', classesPerWeek: null, expectedClasses: null };
      byCode[s.code] = sub;
      sub.bias = s.bias; // stripped by Store.normalize on save
      return sub;
    });
    for (const day of Object.keys(GRID)) {
      data.timetable[day] = {};
      for (const pid of Object.keys(GRID[day])) {
        const [code, lab] = GRID[day][pid];
        data.timetable[day][pid] = { subjectId: byCode[code].id, lab: !!lab };
      }
    }

    // Mark attendance for every teaching day up to (but not including) the most recent one, so the
    // "you haven't marked classes" reminder has something real to point at.
    const today = todayStr || new Date().toISOString().slice(0, 10);
    const semEnd = data.settings.semester.end;
    const upto = today > semEnd ? semEnd : today;
    const ctx = { data, index: Calc.calendarIndex(data.calendar.entries, data.settings.semester.start, semEnd) };
    const teachingDays = [];
    for (const d of Calc.eachDay(data.settings.semester.start, upto)) {
      if (Calc.dayPlan(d, ctx).teaching) teachingDays.push(d);
    }
    teachingDays.pop(); // leave the most recent teaching day unmarked (demo for the reminder banner)
    for (const date of teachingDays) {
      const plan = Calc.dayPlan(date, ctx);
      for (const cell of Calc.cellsForDay(data.timetable, plan.weekday)) {
        const subject = data.subjects.find((s) => s.id === cell.subjectId);
        const r = roll(`${subject.code}|${date}|${cell.periodId}`);
        const bias = subject.bias == null ? 0.85 : subject.bias;
        let status = 'present';
        if (r >= bias) status = r < bias + (1 - bias) * 0.75 ? 'absent' : 'cancelled';
        if (r > 0.985) status = 'leave';
        data.records.push({ id: Store.uid('rec'), date, subjectId: subject.id, slotKey: cell.key, kind: cell.lab ? 'lab' : 'lecture', status, note: '', at: `${date}T09:30:00.000Z` });
      }
    }
    // Two extra classes (not in the timetable) the way a lab makeup would be entered by hand.
    // They sit a few teaching days back so the most recent day stays unmarked for the reminder.
    const pick = (back) => teachingDays[Math.max(0, teachingDays.length - back)] || upto;
    const ds = byCode.CS2001;
    const dbms = byCode.CS2005;
    if (ds) {
      data.records.push({ id: Store.uid('rec'), date: pick(5), subjectId: ds.id, slotKey: null, kind: 'extra', status: 'present', note: 'Makeup class', at: new Date().toISOString() });
    }
    if (dbms) {
      data.records.push({ id: Store.uid('rec'), date: pick(8), subjectId: dbms.id, slotKey: null, kind: 'extra', status: 'absent', note: 'Extra tutorial', at: new Date().toISOString() });
    }
    return Store.normalize(data);
  }

  const api = { build, isDemo };
  global.AD = global.AD || {};
  global.AD.Sample = api;
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
})(typeof window !== 'undefined' ? window : globalThis);
