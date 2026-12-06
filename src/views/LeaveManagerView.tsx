import React, { useState, useMemo, useEffect } from 'react';
import { jsPDF } from 'jspdf';
import {
  CalendarCheck2, Users, Building2, Plus, Search, Download, Share2,
  CheckCircle2, Clock, XCircle, Ban, Edit3, Trash2, ChevronLeft,
  ChevronRight, FileText, UserPlus, Sparkles, Filter, X, Phone,
  Briefcase, Calendar, ClipboardList, BarChart3, ShieldCheck,
  AlertTriangle, ChevronDown, ChevronUp, SlidersHorizontal, Link2,
  Upload, Image as ImageIcon
} from 'lucide-react';

export type OrgCategory =
  | 'Government Hospital'
  | 'Hospital / Clinic'
  | 'School / College'
  | 'Corporate / Office'
  | 'Govt Department'
  | 'Shop / Retail'
  | 'Factory / Workshop'
  | 'NGO / Trust'
  | 'Other Organization';

export type LeaveTypeKey =
  | 'CASUAL'
  | 'SICK'
  | 'EARNED'
  | 'DUTY'
  | 'HALF_DAY'
  | 'SHORT'
  | 'UNPAID'
  | 'PARENTAL'
  | 'CUSTOM';

export type LeaveStatus = 'APPROVED' | 'PENDING' | 'REJECTED' | 'CANCELLED';

export type WeekendRule = 'SUNDAY_ONLY' | 'SAT_SUN' | 'NONE';

export type QuotaPolicyMode = 'YEARLY' | 'MONTHLY' | 'BOTH';

export interface LeaveOrgProfile {
  name: string;
  category: OrgCategory;
  address: string;
  signatoryName: string;
  signatoryTitle: string;
  logoDataUrl?: string;
  quotaPolicyMode: QuotaPolicyMode;
  defaultCasualQuota: number;
  defaultSickQuota: number;
  defaultEarnedQuota: number;
  defaultDutyQuota: number;
  defaultOtherQuota: number;
  defaultMonthlyCasualQuota: number;
  defaultMonthlySickQuota: number;
  defaultMonthlyEarnedQuota: number;
  defaultMonthlyDutyQuota: number;
  defaultMonthlyOtherQuota: number;
  weekendRule: WeekendRule;
}

export interface LeaveEmployee {
  id: string;
  empCode: string;
  name: string;
  designation: string;
  department: string;
  phone: string;
  casualQuota: number;
  sickQuota: number;
  earnedQuota: number;
  dutyQuota: number;
  otherQuota: number;
  monthlyCasualQuota: number;
  monthlySickQuota: number;
  monthlyEarnedQuota: number;
  monthlyDutyQuota: number;
  monthlyOtherQuota: number;
  active: boolean;
}

export interface LeaveRecord {
  id: string;
  employeeId: string;
  employeeName: string;
  designation: string;
  department: string;
  leaveType: LeaveTypeKey;
  customTypeLabel?: string;
  fromDate: string; // YYYY-MM-DD
  toDate: string;   // YYYY-MM-DD
  appliedDate: string; // YYYY-MM-DD
  days: number;
  excludeWeekends: boolean;
  reason: string;
  relieverName: string;
  status: LeaveStatus;
  approvedBy: string;
  createdAt: string;
}

interface LeaveStoreState {
  org: LeaveOrgProfile;
  employees: LeaveEmployee[];
  leaves: LeaveRecord[];
}

const STORAGE_KEY = 'hikmah_leave_manager_v1';
const EMPLOYEES_STORAGE_KEY = 'hikmah_leave_employees_v1';

const ORG_CATEGORIES: OrgCategory[] = [
  'Government Hospital',
  'Hospital / Clinic',
  'School / College',
  'Corporate / Office',
  'Govt Department',
  'Shop / Retail',
  'Factory / Workshop',
  'NGO / Trust',
  'Other Organization',
];

const LEAVE_TYPES: {
  key: LeaveTypeKey;
  label: string;
  shortCode: string;
  badgeClass: string;
  pdfRgb: [number, number, number];
}[] = [
  { key: 'CASUAL', label: 'Casual Leave', shortCode: 'CL', badgeClass: 'bg-indigo-100 text-indigo-800 dark:bg-indigo-950/70 dark:text-indigo-300', pdfRgb: [79, 70, 229] },
  { key: 'SICK', label: 'Sick / Medical Leave', shortCode: 'SL', badgeClass: 'bg-rose-100 text-rose-800 dark:bg-rose-950/70 dark:text-rose-300', pdfRgb: [225, 29, 72] },
  { key: 'EARNED', label: 'Earned / Annual Leave', shortCode: 'EL', badgeClass: 'bg-emerald-100 text-emerald-800 dark:bg-emerald-950/70 dark:text-emerald-300', pdfRgb: [5, 150, 105] },
  { key: 'DUTY', label: 'Official / Duty Leave', shortCode: 'OD', badgeClass: 'bg-sky-100 text-sky-800 dark:bg-sky-950/70 dark:text-sky-300', pdfRgb: [2, 132, 199] },
  { key: 'HALF_DAY', label: 'Half-Day Leave', shortCode: 'HD', badgeClass: 'bg-amber-100 text-amber-800 dark:bg-amber-950/70 dark:text-amber-300', pdfRgb: [217, 119, 6] },
  { key: 'SHORT', label: 'Short Leave (Hours)', shortCode: 'SH', badgeClass: 'bg-orange-100 text-orange-800 dark:bg-orange-950/70 dark:text-orange-300', pdfRgb: [234, 88, 12] },
  { key: 'UNPAID', label: 'Leave Without Pay', shortCode: 'LWP', badgeClass: 'bg-slate-200 text-slate-800 dark:bg-slate-800 dark:text-slate-300', pdfRgb: [71, 85, 105] },
  { key: 'PARENTAL', label: 'Maternity / Paternity', shortCode: 'ML', badgeClass: 'bg-fuchsia-100 text-fuchsia-800 dark:bg-fuchsia-950/70 dark:text-fuchsia-300', pdfRgb: [192, 38, 211] },
  { key: 'CUSTOM', label: 'Other / Custom Leave', shortCode: 'OT', badgeClass: 'bg-violet-100 text-violet-800 dark:bg-violet-950/70 dark:text-violet-300', pdfRgb: [124, 58, 237] },
];

const MONTH_NAMES = [
  'January', 'February', 'March', 'April', 'May', 'June',
  'July', 'August', 'September', 'October', 'November', 'December',
];

function todayStr(): string {
  const d = new Date();
  const y = d.getFullYear();
  const m = String(d.getMonth() + 1).padStart(2, '0');
  const day = String(d.getDate()).padStart(2, '0');
  return `${y}-${m}-${day}`;
}

function getDefaultStore(): LeaveStoreState {
  return {
    org: {
      name: 'My Organization',
      category: 'Hospital / Clinic',
      address: 'Main Campus / Office Block',
      signatoryName: 'HR / Admin Officer',
      signatoryTitle: 'Authorized Signatory',
      quotaPolicyMode: 'BOTH',
      defaultCasualQuota: 15,
      defaultSickQuota: 12,
      defaultEarnedQuota: 20,
      defaultDutyQuota: 10,
      defaultOtherQuota: 5,
      defaultMonthlyCasualQuota: 2,
      defaultMonthlySickQuota: 2,
      defaultMonthlyEarnedQuota: 3,
      defaultMonthlyDutyQuota: 2,
      defaultMonthlyOtherQuota: 1,
      weekendRule: 'SUNDAY_ONLY',
    },
    employees: [],
    leaves: [],
  };
}

function getDemoSampleData(): LeaveStoreState {
  const now = new Date();
  const ym = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, '0')}`;
  return {
    org: {
      name: 'Al-Shifa Medical & Academic Center',
      category: 'Hospital / Clinic',
      address: 'Main University Road, Suite 04',
      signatoryName: 'Dr. Tahir Khan',
      signatoryTitle: 'Medical Superintendent',
      quotaPolicyMode: 'BOTH',
      defaultCasualQuota: 15,
      defaultSickQuota: 12,
      defaultEarnedQuota: 20,
      defaultDutyQuota: 10,
      defaultOtherQuota: 5,
      defaultMonthlyCasualQuota: 2,
      defaultMonthlySickQuota: 2,
      defaultMonthlyEarnedQuota: 3,
      defaultMonthlyDutyQuota: 2,
      defaultMonthlyOtherQuota: 1,
      weekendRule: 'SUNDAY_ONLY',
    },
    employees: [
      { id: 'emp_1', empCode: 'EMP-101', name: 'Dr. Ayesha Siddiqa', designation: 'Senior Medical Officer', department: 'Emergency Ward', phone: '923001234567', casualQuota: 15, sickQuota: 12, earnedQuota: 20, dutyQuota: 10, otherQuota: 5, monthlyCasualQuota: 2, monthlySickQuota: 2, monthlyEarnedQuota: 3, monthlyDutyQuota: 2, monthlyOtherQuota: 1, active: true },
      { id: 'emp_2', empCode: 'EMP-102', name: 'Imran Ullah', designation: 'Head Clerk / HR', department: 'Administration', phone: '923459876543', casualQuota: 15, sickQuota: 12, earnedQuota: 20, dutyQuota: 12, otherQuota: 5, monthlyCasualQuota: 2, monthlySickQuota: 2, monthlyEarnedQuota: 3, monthlyDutyQuota: 3, monthlyOtherQuota: 1, active: true },
      { id: 'emp_3', empCode: 'EMP-103', name: 'Sana Mir', designation: 'Charge Nurse', department: 'ICU Unit', phone: '923127654321', casualQuota: 12, sickQuota: 15, earnedQuota: 18, dutyQuota: 8, otherQuota: 5, monthlyCasualQuota: 2, monthlySickQuota: 2, monthlyEarnedQuota: 2, monthlyDutyQuota: 2, monthlyOtherQuota: 1, active: true },
      { id: 'emp_4', empCode: 'EMP-104', name: 'Bilal Ahmed', designation: 'Pharmacy Dispenser', department: 'Pharmacy', phone: '923335554443', casualQuota: 15, sickQuota: 12, earnedQuota: 20, dutyQuota: 10, otherQuota: 5, monthlyCasualQuota: 2, monthlySickQuota: 2, monthlyEarnedQuota: 3, monthlyDutyQuota: 2, monthlyOtherQuota: 1, active: true },
    ],
    leaves: [
      {
        id: 'lv_1', employeeId: 'emp_1', employeeName: 'Dr. Ayesha Siddiqa', designation: 'Senior Medical Officer', department: 'Emergency Ward',
        leaveType: 'CASUAL', fromDate: `${ym}-03`, toDate: `${ym}-04`, appliedDate: `${ym}-02`,
        days: 2, excludeWeekends: true, reason: 'Urgent family commitment out of station', relieverName: 'Dr. Kamran',
        status: 'APPROVED', approvedBy: 'Dr. Tahir Khan', createdAt: new Date().toISOString(),
      },
      {
        id: 'lv_2', employeeId: 'emp_1', employeeName: 'Dr. Ayesha Siddiqa', designation: 'Senior Medical Officer', department: 'Emergency Ward',
        leaveType: 'SICK', fromDate: `${ym}-12`, toDate: `${ym}-12`, appliedDate: `${ym}-12`,
        days: 1, excludeWeekends: false, reason: 'Acute fever & viral flu', relieverName: 'Dr. Nadia',
        status: 'APPROVED', approvedBy: 'Dr. Tahir Khan', createdAt: new Date().toISOString(),
      },
      {
        id: 'lv_3', employeeId: 'emp_2', employeeName: 'Imran Ullah', designation: 'Head Clerk / HR', department: 'Administration',
        leaveType: 'DUTY', fromDate: `${ym}-08`, toDate: `${ym}-09`, appliedDate: `${ym}-07`,
        days: 2, excludeWeekends: false, reason: 'Directorate audit & treasury verification duty', relieverName: 'Usman Ali',
        status: 'APPROVED', approvedBy: 'Dr. Tahir Khan', createdAt: new Date().toISOString(),
      },
      {
        id: 'lv_4', employeeId: 'emp_3', employeeName: 'Sana Mir', designation: 'Charge Nurse', department: 'ICU Unit',
        leaveType: 'HALF_DAY', fromDate: `${ym}-15`, toDate: `${ym}-15`, appliedDate: `${ym}-15`,
        days: 0.5, excludeWeekends: false, reason: 'Morning medical appointment (half shift)', relieverName: 'Nurse Hina',
        status: 'APPROVED', approvedBy: 'Dr. Tahir Khan', createdAt: new Date().toISOString(),
      },
      {
        id: 'lv_5', employeeId: 'emp_4', employeeName: 'Bilal Ahmed', designation: 'Pharmacy Dispenser', department: 'Pharmacy',
        leaveType: 'SICK', fromDate: `${ym}-18`, toDate: `${ym}-19`, appliedDate: `${ym}-18`,
        days: 2, excludeWeekends: true, reason: 'Dental extraction & rest advised', relieverName: 'Tariq Shah',
        status: 'PENDING', approvedBy: 'Dr. Tahir Khan', createdAt: new Date().toISOString(),
      },
    ],
  };
}

function normalizeEmployee(raw: Partial<LeaveEmployee>, org: LeaveOrgProfile, idx = 0): LeaveEmployee {
  return {
    id: raw.id || `emp_${Date.now()}_${idx}`,
    empCode: raw.empCode || `EMP-${101 + idx}`,
    name: raw.name || 'Staff Member',
    designation: raw.designation || 'Staff',
    department: raw.department || 'General',
    phone: raw.phone || '',
    casualQuota: typeof raw.casualQuota === 'number' ? raw.casualQuota : org.defaultCasualQuota,
    sickQuota: typeof raw.sickQuota === 'number' ? raw.sickQuota : org.defaultSickQuota,
    earnedQuota: typeof raw.earnedQuota === 'number' ? raw.earnedQuota : org.defaultEarnedQuota,
    dutyQuota: typeof raw.dutyQuota === 'number' ? raw.dutyQuota : org.defaultDutyQuota,
    otherQuota: typeof raw.otherQuota === 'number' ? raw.otherQuota : org.defaultOtherQuota,
    monthlyCasualQuota: typeof raw.monthlyCasualQuota === 'number' ? raw.monthlyCasualQuota : org.defaultMonthlyCasualQuota,
    monthlySickQuota: typeof raw.monthlySickQuota === 'number' ? raw.monthlySickQuota : org.defaultMonthlySickQuota,
    monthlyEarnedQuota: typeof raw.monthlyEarnedQuota === 'number' ? raw.monthlyEarnedQuota : org.defaultMonthlyEarnedQuota,
    monthlyDutyQuota: typeof raw.monthlyDutyQuota === 'number' ? raw.monthlyDutyQuota : org.defaultMonthlyDutyQuota,
    monthlyOtherQuota: typeof raw.monthlyOtherQuota === 'number' ? raw.monthlyOtherQuota : org.defaultMonthlyOtherQuota,
    active: raw.active !== false,
  };
}

function loadStore(): LeaveStoreState {
  const defaults = getDefaultStore();
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    const rawEmployees = localStorage.getItem(EMPLOYEES_STORAGE_KEY);
    if (!raw && !rawEmployees) return defaults;
    const parsed = raw ? (JSON.parse(raw) as Partial<LeaveStoreState>) : {};
    const org: LeaveOrgProfile = { ...defaults.org, ...(parsed.org || {}) };
    let empsRaw: Partial<LeaveEmployee>[] = Array.isArray(parsed.employees) ? parsed.employees : [];
    if (empsRaw.length === 0 && rawEmployees) {
      const parsedEmps = JSON.parse(rawEmployees);
      if (Array.isArray(parsedEmps)) empsRaw = parsedEmps;
    }
    return {
      org,
      employees: empsRaw.map((e, i) => normalizeEmployee(e, org, i)),
      leaves: Array.isArray(parsed.leaves) ? parsed.leaves : [],
    };
  } catch {
    return defaults;
  }
}

function computeLeaveDays(
  fromDate: string,
  toDate: string,
  leaveType: LeaveTypeKey,
  excludeWeekends: boolean,
  weekendRule: WeekendRule
): number {
  if (leaveType === 'HALF_DAY') return 0.5;
  if (leaveType === 'SHORT') return 0.25;
  if (!fromDate || !toDate) return 1;
  const start = new Date(`${fromDate}T00:00:00`);
  const end = new Date(`${toDate}T00:00:00`);
  if (isNaN(start.getTime()) || isNaN(end.getTime())) return 1;
  if (end < start) return 1;

  let count = 0;
  const cursor = new Date(start);
  let safety = 0;
  while (cursor <= end && safety < 400) {
    const dow = cursor.getDay(); // 0=Sun, 6=Sat
    const isWeekend =
      weekendRule === 'SUNDAY_ONLY'
        ? dow === 0
        : weekendRule === 'SAT_SUN'
        ? dow === 0 || dow === 6
        : false;
    if (!excludeWeekends || !isWeekend) {
      count += 1;
    }
    cursor.setDate(cursor.getDate() + 1);
    safety++;
  }
  return Math.max(0.5, count);
}

/**
 * Overlap check: returns the portion of a leave record's days that fall inside `year`-`month` (1-12).
 * If entire leave is inside that month, returns `leave.days`. If spanning months, prorates exact overlapping calendar days cleanly.
 */
function getDaysInMonthForLeave(leave: LeaveRecord, year: number, month1To12: number): number {
  const mStart = new Date(year, month1To12 - 1, 1);
  const mEnd = new Date(year, month1To12, 0); // last day of month
  const lStart = new Date(`${leave.fromDate}T00:00:00`);
  const lEnd = new Date(`${leave.toDate}T00:00:00`);
  if (isNaN(lStart.getTime()) || isNaN(lEnd.getTime())) return 0;
  if (lEnd < mStart || lStart > mEnd) return 0;

  // If completely inside the selected month, return exact recorded leave.days (handles half-day/short/weekend-excluded accurately)
  if (lStart >= mStart && lEnd <= mEnd) {
    return leave.days;
  }

  // Cross-month span: count overlapping days proportional to total span
  const overlapStart = lStart > mStart ? lStart : mStart;
  const overlapEnd = lEnd < mEnd ? lEnd : mEnd;
  const overlapCalDays = Math.floor((overlapEnd.getTime() - overlapStart.getTime()) / 86400000) + 1;
  const totalCalDays = Math.max(1, Math.floor((lEnd.getTime() - lStart.getTime()) / 86400000) + 1);
  return Math.round(((overlapCalDays / totalCalDays) * leave.days) * 10) / 10;
}

function getLeaveMeta(type: LeaveTypeKey, customLabel?: string) {
  const found = LEAVE_TYPES.find((t) => t.key === type) || LEAVE_TYPES[0];
  return {
    ...found,
    displayLabel: type === 'CUSTOM' && customLabel?.trim() ? customLabel.trim() : found.label,
  };
}

function formatDaysNum(n: number): string {
  return Number.isInteger(n) ? String(n) : n.toFixed(1).replace(/\.0$/, '');
}

type QuotaBucketKey = 'CASUAL' | 'SICK' | 'EARNED' | 'DUTY' | 'OTHER' | 'UNPAID';

function getQuotaBucketForLeaveType(type: LeaveTypeKey): QuotaBucketKey {
  switch (type) {
    case 'CASUAL': return 'CASUAL';
    case 'SICK': return 'SICK';
    case 'EARNED': return 'EARNED';
    case 'DUTY': return 'DUTY';
    case 'UNPAID': return 'UNPAID';
    default: return 'OTHER'; // HALF_DAY, SHORT, PARENTAL, CUSTOM
  }
}

interface QuotaBucketStats {
  bucket: QuotaBucketKey;
  label: string;
  quota: number | null;
  approved: number;
  pending: number;
  remaining: number | null;
  monthlyQuota: number | null;
  monthlyApproved: number;
  monthlyPending: number;
  monthlyRemaining: number | null;
}

interface EmployeeQuotaOverview {
  buckets: Record<QuotaBucketKey, QuotaBucketStats>;
  totalApproved: number;
  totalPending: number;
  totalMonthApproved: number;
  totalMonthPending: number;
  linkedLeaves: LeaveRecord[];
}

function computeEmployeeQuotaOverview(
  emp: LeaveEmployee,
  allLeaves: LeaveRecord[],
  year: number,
  month = new Date().getMonth() + 1,
  excludeLeaveId?: string | null
): EmployeeQuotaOverview {
  const empLeaves = allLeaves
    .filter((l) => l.employeeId === emp.id)
    .sort((a, b) => b.fromDate.localeCompare(a.fromDate) || b.createdAt.localeCompare(a.createdAt));

  const approvedByBucket: Record<QuotaBucketKey, number> = {
    CASUAL: 0, SICK: 0, EARNED: 0, DUTY: 0, OTHER: 0, UNPAID: 0,
  };
  const pendingByBucket: Record<QuotaBucketKey, number> = {
    CASUAL: 0, SICK: 0, EARNED: 0, DUTY: 0, OTHER: 0, UNPAID: 0,
  };
  const monthApprovedByBucket: Record<QuotaBucketKey, number> = {
    CASUAL: 0, SICK: 0, EARNED: 0, DUTY: 0, OTHER: 0, UNPAID: 0,
  };
  const monthPendingByBucket: Record<QuotaBucketKey, number> = {
    CASUAL: 0, SICK: 0, EARNED: 0, DUTY: 0, OTHER: 0, UNPAID: 0,
  };

  let totalApproved = 0;
  let totalPending = 0;
  let totalMonthApproved = 0;
  let totalMonthPending = 0;

  empLeaves.forEach((l) => {
    if (excludeLeaveId && l.id === excludeLeaveId) return;
    let yearDays = 0;
    for (let m = 1; m <= 12; m++) {
      yearDays += getDaysInMonthForLeave(l, year, m);
    }
    const monthDays = getDaysInMonthForLeave(l, year, month);
    if (yearDays <= 0 && monthDays <= 0) return;
    const b = getQuotaBucketForLeaveType(l.leaveType);
    if (l.status === 'APPROVED') {
      if (yearDays > 0) {
        approvedByBucket[b] = Math.round((approvedByBucket[b] + yearDays) * 10) / 10;
        totalApproved = Math.round((totalApproved + yearDays) * 10) / 10;
      }
      if (monthDays > 0) {
        monthApprovedByBucket[b] = Math.round((monthApprovedByBucket[b] + monthDays) * 10) / 10;
        totalMonthApproved = Math.round((totalMonthApproved + monthDays) * 10) / 10;
      }
    } else if (l.status === 'PENDING') {
      if (yearDays > 0) {
        pendingByBucket[b] = Math.round((pendingByBucket[b] + yearDays) * 10) / 10;
        totalPending = Math.round((totalPending + yearDays) * 10) / 10;
      }
      if (monthDays > 0) {
        monthPendingByBucket[b] = Math.round((monthPendingByBucket[b] + monthDays) * 10) / 10;
        totalMonthPending = Math.round((totalMonthPending + monthDays) * 10) / 10;
      }
    }
  });

  const makeStat = (
    bucket: QuotaBucketKey,
    label: string,
    quota: number | null,
    monthlyQuota: number | null
  ): QuotaBucketStats => ({
    bucket,
    label,
    quota,
    approved: approvedByBucket[bucket],
    pending: pendingByBucket[bucket],
    remaining: quota === null ? null : Math.round((quota - approvedByBucket[bucket]) * 10) / 10,
    monthlyQuota,
    monthlyApproved: monthApprovedByBucket[bucket],
    monthlyPending: monthPendingByBucket[bucket],
    monthlyRemaining: monthlyQuota === null ? null : Math.round((monthlyQuota - monthApprovedByBucket[bucket]) * 10) / 10,
  });

  return {
    buckets: {
      CASUAL: makeStat('CASUAL', 'Casual (CL)', emp.casualQuota, emp.monthlyCasualQuota),
      SICK: makeStat('SICK', 'Sick (SL)', emp.sickQuota, emp.monthlySickQuota),
      EARNED: makeStat('EARNED', 'Earned (EL)', emp.earnedQuota, emp.monthlyEarnedQuota),
      DUTY: makeStat('DUTY', 'Duty (OD)', emp.dutyQuota, emp.monthlyDutyQuota),
      OTHER: makeStat('OTHER', 'Half/Short/Other', emp.otherQuota, emp.monthlyOtherQuota),
      UNPAID: makeStat('UNPAID', 'Leave Without Pay', null, null),
    },
    totalApproved,
    totalPending,
    totalMonthApproved,
    totalMonthPending,
    linkedLeaves: empLeaves,
  };
}

interface LeaveManagerViewProps {
  showToast: (msg: string) => void;
}

interface ShareDialogPayload {
  title: string;
  fileName: string;
  pdfBlob: Blob;
  whatsappText: string;
  defaultPhone?: string;
}

export const LeaveManagerView: React.FC<LeaveManagerViewProps> = ({ showToast }) => {
  const [store, setStore] = useState<LeaveStoreState>(() => loadStore());
  const [activeTab, setActiveTab] = useState<'DAILY' | 'CALENDAR' | 'EMPLOYEE_MONTH' | 'ORG_MONTH' | 'STAFF_ORG'>('DAILY');

  // Selected Month & Year across ledgers
  const now = new Date();
  const [selectedYear, setSelectedYear] = useState<number>(now.getFullYear());
  const [selectedMonth, setSelectedMonth] = useState<number>(now.getMonth() + 1); // 1..12

  // Daily Filter
  const [dailySearch, setDailySearch] = useState('');
  const [dailyTypeFilter, setDailyTypeFilter] = useState<LeaveTypeKey | 'ALL'>('ALL');
  const [dailyStatusFilter, setDailyStatusFilter] = useState<LeaveStatus | 'ALL'>('ALL');
  const [dailyDateFilter, setDailyDateFilter] = useState<string>(''); // blank = all dates

  // Visual Calendar Filter & Selected Day State
  const [calEmpFilter, setCalEmpFilter] = useState<string>('ALL');
  const [calDeptFilter, setCalDeptFilter] = useState<string>('ALL');
  const [calStatusFilter, setCalStatusFilter] = useState<'ACTIVE' | 'APPROVED' | 'ALL'>('ACTIVE');
  const [selectedCalendarDate, setSelectedCalendarDate] = useState<string>(todayStr());

  // Employee Monthly Ledger selection
  const [selectedEmployeeId, setSelectedEmployeeId] = useState<string>(() => {
    const initial = loadStore();
    return initial.employees[0]?.id || '';
  });

  // Modals: Record/Edit Leave, Add/Edit Employee, Org Setup, WhatsApp Share Sheet
  const [showLeaveModal, setShowLeaveModal] = useState(false);
  const [editingLeaveId, setEditingLeaveId] = useState<string | null>(null);
  const [showEmployeeModal, setShowEmployeeModal] = useState(false);
  const [editingEmployeeId, setEditingEmployeeId] = useState<string | null>(null);
  const [sharePayload, setSharePayload] = useState<ShareDialogPayload | null>(null);
  const [shareTargetPhone, setShareTargetPhone] = useState('');

  // Leave Form State
  const [lvEmpId, setLvEmpId] = useState('');
  const [lvQuickName, setLvQuickName] = useState('');
  const [lvQuickDesig, setLvQuickDesig] = useState('');
  const [lvQuickDept, setLvQuickDept] = useState('');
  const [lvType, setLvType] = useState<LeaveTypeKey>('CASUAL');
  const [lvCustomType, setLvCustomType] = useState('');
  const [lvFromDate, setLvFromDate] = useState(todayStr());
  const [lvToDate, setLvToDate] = useState(todayStr());
  const [lvAppliedDate, setLvAppliedDate] = useState(todayStr());
  const [lvExcludeWeekends, setLvExcludeWeekends] = useState(true);
  const [lvDaysManual, setLvDaysManual] = useState<string>('');
  const [lvReason, setLvReason] = useState('');
  const [lvReliever, setLvReliever] = useState('');
  const [lvStatus, setLvStatus] = useState<LeaveStatus>('APPROVED');
  const [lvApprover, setLvApprover] = useState(store.org.signatoryName);

  // Employee Form State
  const [empCode, setEmpCode] = useState('');
  const [empName, setEmpName] = useState('');
  const [empDesig, setEmpDesig] = useState('');
  const [empDept, setEmpDept] = useState('');
  const [empPhone, setEmpPhone] = useState('');
  const [empCasualQ, setEmpCasualQ] = useState(String(store.org.defaultCasualQuota));
  const [empSickQ, setEmpSickQ] = useState(String(store.org.defaultSickQuota));
  const [empEarnedQ, setEmpEarnedQ] = useState(String(store.org.defaultEarnedQuota));
  const [empDutyQ, setEmpDutyQ] = useState(String(store.org.defaultDutyQuota));
  const [empOtherQ, setEmpOtherQ] = useState(String(store.org.defaultOtherQuota));
  const [empMonthlyCasualQ, setEmpMonthlyCasualQ] = useState(String(store.org.defaultMonthlyCasualQuota));
  const [empMonthlySickQ, setEmpMonthlySickQ] = useState(String(store.org.defaultMonthlySickQuota));
  const [empMonthlyEarnedQ, setEmpMonthlyEarnedQ] = useState(String(store.org.defaultMonthlyEarnedQuota));
  const [empMonthlyDutyQ, setEmpMonthlyDutyQ] = useState(String(store.org.defaultMonthlyDutyQuota));
  const [empMonthlyOtherQ, setEmpMonthlyOtherQ] = useState(String(store.org.defaultMonthlyOtherQuota));

  // Persistent Employee Directory & Linked Quota UI States
  const [staffSearch, setStaffSearch] = useState('');
  const [staffDeptFilter, setStaffDeptFilter] = useState('ALL');
  const [expandedEmpId, setExpandedEmpId] = useState<string | null>(null);
  const [editingQuotasEmpId, setEditingQuotasEmpId] = useState<string | null>(null);

  // Persist both full store and persistent employee quota list to localStorage
  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(store));
      localStorage.setItem(EMPLOYEES_STORAGE_KEY, JSON.stringify(store.employees));
    } catch {
      // ignore quota errors
    }
  }, [store]);

  useEffect(() => {
    if (!selectedEmployeeId && store.employees.length > 0) {
      setSelectedEmployeeId(store.employees[0].id);
    }
  }, [store.employees, selectedEmployeeId]);

  const autoCalcDays = useMemo(
    () => computeLeaveDays(lvFromDate, lvToDate, lvType, lvExcludeWeekends, store.org.weekendRule),
    [lvFromDate, lvToDate, lvType, lvExcludeWeekends, store.org.weekendRule]
  );

  const effectiveFormDays = lvDaysManual.trim() !== '' && !isNaN(Number(lvDaysManual))
    ? Math.max(0.25, Number(lvDaysManual))
    : autoCalcDays;

  const shiftMonth = (delta: number) => {
    let m = selectedMonth + delta;
    let y = selectedYear;
    if (m < 1) { m = 12; y -= 1; }
    if (m > 12) { m = 1; y += 1; }
    setSelectedMonth(m);
    setSelectedYear(y);
  };

  // Today stats
  const today = todayStr();
  const todayLeaves = useMemo(
    () => store.leaves.filter((l) => l.status !== 'REJECTED' && l.status !== 'CANCELLED' && l.fromDate <= today && l.toDate >= today),
    [store.leaves, today]
  );
  const pendingCount = useMemo(
    () => store.leaves.filter((l) => l.status === 'PENDING').length,
    [store.leaves]
  );

  // Filtered daily applications
  const filteredDailyLeaves = useMemo(() => {
    const q = dailySearch.trim().toLowerCase();
    return store.leaves
      .filter((l) => {
        if (dailyTypeFilter !== 'ALL' && l.leaveType !== dailyTypeFilter) return false;
        if (dailyStatusFilter !== 'ALL' && l.status !== dailyStatusFilter) return false;
        if (dailyDateFilter && !(l.fromDate <= dailyDateFilter && l.toDate >= dailyDateFilter)) return false;
        if (q) {
          const typeLabel = getLeaveMeta(l.leaveType, l.customTypeLabel).displayLabel.toLowerCase();
          return (
            l.employeeName.toLowerCase().includes(q) ||
            l.designation.toLowerCase().includes(q) ||
            l.department.toLowerCase().includes(q) ||
            l.reason.toLowerCase().includes(q) ||
            typeLabel.includes(q)
          );
        }
        return true;
      })
      .sort((a, b) => b.fromDate.localeCompare(a.fromDate) || b.createdAt.localeCompare(a.createdAt));
  }, [store.leaves, dailySearch, dailyTypeFilter, dailyStatusFilter, dailyDateFilter]);

  // Selected Employee Monthly Data
  const selectedEmployee = useMemo(
    () => store.employees.find((e) => e.id === selectedEmployeeId) || null,
    [store.employees, selectedEmployeeId]
  );

  const employeeMonthlyRecords = useMemo(() => {
    if (!selectedEmployee) return [];
    return store.leaves
      .filter((l) => l.employeeId === selectedEmployee.id && getDaysInMonthForLeave(l, selectedYear, selectedMonth) > 0)
      .map((l) => ({
        record: l,
        monthDays: getDaysInMonthForLeave(l, selectedYear, selectedMonth),
      }))
      .sort((a, b) => a.record.fromDate.localeCompare(b.record.fromDate));
  }, [store.leaves, selectedEmployee, selectedYear, selectedMonth]);

  const employeeMonthSummary = useMemo(() => {
    const byType: Record<LeaveTypeKey, number> = {
      CASUAL: 0, SICK: 0, EARNED: 0, DUTY: 0, HALF_DAY: 0, SHORT: 0, UNPAID: 0, PARENTAL: 0, CUSTOM: 0,
    };
    let approvedDays = 0;
    let pendingDays = 0;
    employeeMonthlyRecords.forEach(({ record, monthDays }) => {
      if (record.status === 'APPROVED') {
        byType[record.leaveType] += monthDays;
        approvedDays += monthDays;
      } else if (record.status === 'PENDING') {
        pendingDays += monthDays;
      }
    });

    // Year-to-date counts for selectedYear
    const ytd = { CASUAL: 0, SICK: 0, EARNED: 0, DUTY: 0, OTHER: 0, TOTAL: 0 };
    if (selectedEmployee) {
      store.leaves
        .filter((l) => l.employeeId === selectedEmployee.id && l.status === 'APPROVED')
        .forEach((l) => {
          for (let m = 1; m <= 12; m++) {
            const d = getDaysInMonthForLeave(l, selectedYear, m);
            if (d > 0) {
              ytd.TOTAL += d;
              if (l.leaveType === 'CASUAL') ytd.CASUAL += d;
              else if (l.leaveType === 'SICK') ytd.SICK += d;
              else if (l.leaveType === 'EARNED') ytd.EARNED += d;
              else if (l.leaveType === 'DUTY') ytd.DUTY += d;
              else if (l.leaveType !== 'UNPAID') ytd.OTHER += d;
            }
          }
        });
    }
    return { byType, approvedDays, pendingDays, ytd };
  }, [employeeMonthlyRecords, store.leaves, selectedEmployee, selectedYear]);

  // Org-Wide Monthly Matrix
  const orgMonthlyRows = useMemo(() => {
    return store.employees.map((emp) => {
      const empLeaves = store.leaves.filter(
        (l) => l.employeeId === emp.id && l.status === 'APPROVED' && getDaysInMonthForLeave(l, selectedYear, selectedMonth) > 0
      );
      let cl = 0, sl = 0, el = 0, od = 0, hd = 0, lwp = 0, other = 0, total = 0;
      empLeaves.forEach((l) => {
        const d = getDaysInMonthForLeave(l, selectedYear, selectedMonth);
        total += d;
        if (l.leaveType === 'CASUAL') cl += d;
        else if (l.leaveType === 'SICK') sl += d;
        else if (l.leaveType === 'EARNED') el += d;
        else if (l.leaveType === 'DUTY') od += d;
        else if (l.leaveType === 'HALF_DAY' || l.leaveType === 'SHORT') hd += d;
        else if (l.leaveType === 'UNPAID') lwp += d;
        else other += d;
      });
      const pending = store.leaves.filter(
        (l) => l.employeeId === emp.id && l.status === 'PENDING' && getDaysInMonthForLeave(l, selectedYear, selectedMonth) > 0
      ).length;
      return { emp, cl, sl, el, od, hd, lwp, other, total, pending, appsCount: empLeaves.length };
    });
  }, [store.employees, store.leaves, selectedYear, selectedMonth]);

  // Open Leave Modal
  const openNewLeaveModal = (presetEmployeeId?: string, presetDate?: string) => {
    setEditingLeaveId(null);
    const defaultEmp = presetEmployeeId || selectedEmployeeId || store.employees[0]?.id || '';
    const baseDate = presetDate || todayStr();
    setLvEmpId(defaultEmp);
    setLvQuickName('');
    setLvQuickDesig('');
    setLvQuickDept('');
    setLvType('CASUAL');
    setLvCustomType('');
    setLvFromDate(baseDate);
    setLvToDate(baseDate);
    setLvAppliedDate(todayStr());
    setLvExcludeWeekends(store.org.weekendRule !== 'NONE');
    setLvDaysManual('');
    setLvReason('');
    setLvReliever('');
    setLvStatus('APPROVED');
    setLvApprover(store.org.signatoryName);
    setShowLeaveModal(true);
  };

  const openEditLeaveModal = (rec: LeaveRecord) => {
    setEditingLeaveId(rec.id);
    setLvEmpId(rec.employeeId);
    setLvQuickName('');
    setLvQuickDesig('');
    setLvQuickDept('');
    setLvType(rec.leaveType);
    setLvCustomType(rec.customTypeLabel || '');
    setLvFromDate(rec.fromDate);
    setLvToDate(rec.toDate);
    setLvAppliedDate(rec.appliedDate);
    setLvExcludeWeekends(rec.excludeWeekends);
    setLvDaysManual(String(rec.days));
    setLvReason(rec.reason);
    setLvReliever(rec.relieverName);
    setLvStatus(rec.status);
    setLvApprover(rec.approvedBy);
    setShowLeaveModal(true);
  };

  const handleSaveLeave = () => {
    let targetEmp = store.employees.find((e) => e.id === lvEmpId);
    let updatedEmployees = store.employees;

    if (!targetEmp) {
      if (!lvQuickName.trim() || !lvQuickDesig.trim()) {
        showToast('Please select an employee or enter Name & Designation');
        return;
      }
      const newEmp: LeaveEmployee = {
        id: `emp_${Date.now()}`,
        empCode: `EMP-${store.employees.length + 101}`,
        name: lvQuickName.trim(),
        designation: lvQuickDesig.trim(),
        department: lvQuickDept.trim() || 'General',
        phone: '',
        casualQuota: store.org.defaultCasualQuota,
        sickQuota: store.org.defaultSickQuota,
        earnedQuota: store.org.defaultEarnedQuota,
        dutyQuota: store.org.defaultDutyQuota,
        otherQuota: store.org.defaultOtherQuota,
        monthlyCasualQuota: store.org.defaultMonthlyCasualQuota,
        monthlySickQuota: store.org.defaultMonthlySickQuota,
        monthlyEarnedQuota: store.org.defaultMonthlyEarnedQuota,
        monthlyDutyQuota: store.org.defaultMonthlyDutyQuota,
        monthlyOtherQuota: store.org.defaultMonthlyOtherQuota,
        active: true,
      };
      targetEmp = newEmp;
      updatedEmployees = [...store.employees, newEmp];
      setSelectedEmployeeId(newEmp.id);
    }

    if (lvToDate < lvFromDate) {
      showToast('To Date cannot be earlier than From Date');
      return;
    }

    const record: LeaveRecord = {
      id: editingLeaveId || `lv_${Date.now()}`,
      employeeId: targetEmp.id,
      employeeName: targetEmp.name,
      designation: targetEmp.designation,
      department: targetEmp.department,
      leaveType: lvType,
      customTypeLabel: lvType === 'CUSTOM' ? (lvCustomType.trim() || 'Special Leave') : undefined,
      fromDate: lvFromDate,
      toDate: lvToDate,
      appliedDate: lvAppliedDate || todayStr(),
      days: effectiveFormDays,
      excludeWeekends: lvExcludeWeekends,
      reason: lvReason.trim() || 'Personal / Official',
      relieverName: lvReliever.trim(),
      status: lvStatus,
      approvedBy: lvApprover.trim() || store.org.signatoryName,
      createdAt: new Date().toISOString(),
    };

    const updatedLeaves = editingLeaveId
      ? store.leaves.map((l) => (l.id === editingLeaveId ? record : l))
      : [record, ...store.leaves];

    setStore({ ...store, employees: updatedEmployees, leaves: updatedLeaves });
    setShowLeaveModal(false);
    showToast(editingLeaveId ? 'Leave application updated' : `Recorded ${formatDaysNum(record.days)}d leave for ${targetEmp.name}`);
  };

  // Employee CRUD
  const openNewEmployeeModal = () => {
    setEditingEmployeeId(null);
    setEmpCode(`EMP-${store.employees.length + 101}`);
    setEmpName('');
    setEmpDesig('');
    setEmpDept('');
    setEmpPhone('');
    setEmpCasualQ(String(store.org.defaultCasualQuota));
    setEmpSickQ(String(store.org.defaultSickQuota));
    setEmpEarnedQ(String(store.org.defaultEarnedQuota));
    setEmpDutyQ(String(store.org.defaultDutyQuota));
    setEmpOtherQ(String(store.org.defaultOtherQuota));
    setEmpMonthlyCasualQ(String(store.org.defaultMonthlyCasualQuota));
    setEmpMonthlySickQ(String(store.org.defaultMonthlySickQuota));
    setEmpMonthlyEarnedQ(String(store.org.defaultMonthlyEarnedQuota));
    setEmpMonthlyDutyQ(String(store.org.defaultMonthlyDutyQuota));
    setEmpMonthlyOtherQ(String(store.org.defaultMonthlyOtherQuota));
    setShowEmployeeModal(true);
  };

  const openEditEmployeeModal = (emp: LeaveEmployee) => {
    setEditingEmployeeId(emp.id);
    setEmpCode(emp.empCode);
    setEmpName(emp.name);
    setEmpDesig(emp.designation);
    setEmpDept(emp.department);
    setEmpPhone(emp.phone);
    setEmpCasualQ(String(emp.casualQuota));
    setEmpSickQ(String(emp.sickQuota));
    setEmpEarnedQ(String(emp.earnedQuota));
    setEmpDutyQ(String(emp.dutyQuota));
    setEmpOtherQ(String(emp.otherQuota));
    setEmpMonthlyCasualQ(String(emp.monthlyCasualQuota));
    setEmpMonthlySickQ(String(emp.monthlySickQuota));
    setEmpMonthlyEarnedQ(String(emp.monthlyEarnedQuota));
    setEmpMonthlyDutyQ(String(emp.monthlyDutyQuota));
    setEmpMonthlyOtherQ(String(emp.monthlyOtherQuota));
    setShowEmployeeModal(true);
  };

  const handleSaveEmployee = () => {
    if (!empName.trim() || !empDesig.trim()) {
      showToast('Employee Name and Designation are required');
      return;
    }
    const newObj: LeaveEmployee = {
      id: editingEmployeeId || `emp_${Date.now()}`,
      empCode: empCode.trim() || `EMP-${store.employees.length + 101}`,
      name: empName.trim(),
      designation: empDesig.trim(),
      department: empDept.trim() || 'General',
      phone: empPhone.trim(),
      casualQuota: Math.max(0, Number(empCasualQ) || 0),
      sickQuota: Math.max(0, Number(empSickQ) || 0),
      earnedQuota: Math.max(0, Number(empEarnedQ) || 0),
      dutyQuota: Math.max(0, Number(empDutyQ) || 0),
      otherQuota: Math.max(0, Number(empOtherQ) || 0),
      monthlyCasualQuota: Math.max(0, Number(empMonthlyCasualQ) || 0),
      monthlySickQuota: Math.max(0, Number(empMonthlySickQ) || 0),
      monthlyEarnedQuota: Math.max(0, Number(empMonthlyEarnedQ) || 0),
      monthlyDutyQuota: Math.max(0, Number(empMonthlyDutyQ) || 0),
      monthlyOtherQuota: Math.max(0, Number(empMonthlyOtherQ) || 0),
      active: true,
    };

    const updatedEmps = editingEmployeeId
      ? store.employees.map((e) => (e.id === editingEmployeeId ? newObj : e))
      : [...store.employees, newObj];
    // Sync updated name/designation into leave records if edited
    const updatedLeaves = editingEmployeeId
      ? store.leaves.map((l) =>
          l.employeeId === editingEmployeeId
            ? { ...l, employeeName: newObj.name, designation: newObj.designation, department: newObj.department }
            : l
        )
      : store.leaves;

    setStore({ ...store, employees: updatedEmps, leaves: updatedLeaves });
    setSelectedEmployeeId(newObj.id);
    setShowEmployeeModal(false);
    showToast(editingEmployeeId ? 'Employee profile & quotas updated' : `Added ${newObj.name}`);
  };

  type EmployeeQuotaField =
    | 'casualQuota'
    | 'sickQuota'
    | 'earnedQuota'
    | 'dutyQuota'
    | 'otherQuota'
    | 'monthlyCasualQuota'
    | 'monthlySickQuota'
    | 'monthlyEarnedQuota'
    | 'monthlyDutyQuota'
    | 'monthlyOtherQuota';

  const handleInlineQuotaUpdate = (
    empId: string,
    field: EmployeeQuotaField,
    nextVal: number
  ) => {
    const clamped = Math.max(0, Math.round(nextVal * 2) / 2);
    setStore((prev) => ({
      ...prev,
      employees: prev.employees.map((e) => (e.id === empId ? { ...e, [field]: clamped } : e)),
    }));
  };

  const handleApplyOrgQuotasToAll = () => {
    if (store.employees.length === 0) {
      showToast('Add employees first to apply organization quotas');
      return;
    }
    setStore((prev) => ({
      ...prev,
      employees: prev.employees.map((emp) => ({
        ...emp,
        casualQuota: prev.org.defaultCasualQuota,
        sickQuota: prev.org.defaultSickQuota,
        earnedQuota: prev.org.defaultEarnedQuota,
        dutyQuota: prev.org.defaultDutyQuota,
        otherQuota: prev.org.defaultOtherQuota,
        monthlyCasualQuota: prev.org.defaultMonthlyCasualQuota,
        monthlySickQuota: prev.org.defaultMonthlySickQuota,
        monthlyEarnedQuota: prev.org.defaultMonthlyEarnedQuota,
        monthlyDutyQuota: prev.org.defaultMonthlyDutyQuota,
        monthlyOtherQuota: prev.org.defaultMonthlyOtherQuota,
      })),
    }));
    showToast(`Applied org yearly & monthly quotas to ${store.employees.length} staff`);
  };

  const handleDeleteEmployee = (empId: string) => {
    setStore({
      ...store,
      employees: store.employees.filter((e) => e.id !== empId),
      leaves: store.leaves.filter((l) => l.employeeId !== empId),
    });
    if (selectedEmployeeId === empId) {
      setSelectedEmployeeId('');
    }
    showToast('Employee & associated leave records removed');
  };

  const triggerBlobDownload = (blob: Blob, fileName: string) => {
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = fileName;
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    setTimeout(() => URL.revokeObjectURL(url), 1500);
  };

  const handleLogoUpload = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    e.target.value = '';
    if (!file) return;
    if (!file.type.startsWith('image/')) {
      showToast('Please select a valid image file (PNG, JPG, WEBP, SVG)');
      return;
    }

    const reader = new FileReader();
    reader.onload = () => {
      const srcUrl = typeof reader.result === 'string' ? reader.result : '';
      if (!srcUrl) return;
      const img = new window.Image();
      img.onload = () => {
        const maxDim = 320;
        const scale = Math.min(1, maxDim / Math.max(img.width || 1, img.height || 1));
        const w = Math.max(1, Math.round((img.width || 128) * scale));
        const h = Math.max(1, Math.round((img.height || 128) * scale));
        const canvas = document.createElement('canvas');
        canvas.width = w;
        canvas.height = h;
        const ctx = canvas.getContext('2d');
        if (ctx) {
          ctx.drawImage(img, 0, 0, w, h);
          const pngDataUrl = canvas.toDataURL('image/png');
          setStore((prev) => ({
            ...prev,
            org: { ...prev.org, logoDataUrl: pngDataUrl },
          }));
          showToast('Organization logo uploaded — will appear on Leave Slips & PDFs');
        }
      };
      img.onerror = () => {
        showToast('Could not read the selected image');
      };
      img.src = srcUrl;
    };
    reader.readAsDataURL(file);
  };

  // ---------------------------------------------------------------------------
  // PDF GENERATORS (jsPDF)
  // ---------------------------------------------------------------------------
  const drawPdfOrgHeader = (
    doc: jsPDF,
    pageW: number,
    bannerH: number,
    bannerRgb: [number, number, number],
    subtitle: string
  ) => {
    doc.setFillColor(bannerRgb[0], bannerRgb[1], bannerRgb[2]);
    doc.rect(0, 0, pageW, bannerH, 'F');

    let textX = 14;
    if (store.org.logoDataUrl) {
      try {
        const boxSize = Math.min(19, bannerH - 8);
        const boxY = (bannerH - boxSize) / 2;
        doc.setFillColor(255, 255, 255);
        doc.roundedRect(14, boxY, boxSize, boxSize, 2, 2, 'F');
        const imgProps = doc.getImageProperties(store.org.logoDataUrl);
        const pad = 1.4;
        const maxSide = boxSize - pad * 2;
        const ratio = (imgProps.width || 1) / (imgProps.height || 1);
        const drawW = ratio >= 1 ? maxSide : maxSide * ratio;
        const drawH = ratio >= 1 ? maxSide / ratio : maxSide;
        const imgX = 14 + (boxSize - drawW) / 2;
        const imgY = boxY + (boxSize - drawH) / 2;
        doc.addImage(store.org.logoDataUrl, 'PNG', imgX, imgY, drawW, drawH);
        textX = 14 + boxSize + 5;
      } catch {
        // Ignore malformed image data and fall back to text-only header
      }
    }

    doc.setTextColor(255, 255, 255);
    doc.setFontSize(14.5);
    doc.setFont('helvetica', 'bold');
    doc.text(store.org.name.toUpperCase(), textX, 11.5);
    doc.setFontSize(9);
    doc.setFont('helvetica', 'normal');
    doc.text(`${store.org.category}  •  ${store.org.address}`, textX, 17.5);
    doc.setFont('helvetica', 'bold');
    doc.text(subtitle, textX, 23.8);
  };

  const buildEmployeeMonthlyPdf = (emp: LeaveEmployee): { blob: Blob; fileName: string; summaryText: string } => {
    const doc = new jsPDF({ orientation: 'portrait', unit: 'mm', format: 'a4' });
    const monthLabel = `${MONTH_NAMES[selectedMonth - 1]} ${selectedYear}`;
    const pageW = doc.internal.pageSize.getWidth();

    drawPdfOrgHeader(doc, pageW, 30, [76, 29, 149], `EMPLOYEE MONTHLY LEAVE STATEMENT — ${monthLabel.toUpperCase()}`);

    // Employee Profile Box
    doc.setFillColor(245, 243, 255);
    doc.setDrawColor(196, 181, 253);
    doc.roundedRect(14, 35, pageW - 28, 24, 2, 2, 'FD');
    doc.setTextColor(30, 27, 75);
    doc.setFontSize(11);
    doc.setFont('helvetica', 'bold');
    doc.text(emp.name, 18, 42);
    doc.setFontSize(9);
    doc.setFont('helvetica', 'normal');
    doc.setTextColor(71, 85, 105);
    doc.text(`Designation: ${emp.designation}   |   Department: ${emp.department}`, 18, 48);
    doc.text(`Employee ID: ${emp.empCode}   |   Contact: ${emp.phone || 'N/A'}   |   Generated: ${todayStr()}`, 18, 54);

    // Breakdown Summary Grid
    let y = 66;
    doc.setTextColor(15, 23, 42);
    doc.setFontSize(10);
    doc.setFont('helvetica', 'bold');
    doc.text(`Monthly Breakdown (${monthLabel})`, 14, y);
    y += 4;

    const mode = store.org.quotaPolicyMode;
    const fmtBoxSub = (monthVal: number, mQuota: number, ytdVal: number, yQuota: number) => {
      if (mode === 'MONTHLY') return `Limit ${formatDaysNum(monthVal)}/${mQuota}d mo`;
      if (mode === 'YEARLY') return `YTD ${formatDaysNum(ytdVal)}/${yQuota}d yr`;
      return `Mo ${formatDaysNum(monthVal)}/${mQuota} • Yr ${formatDaysNum(ytdVal)}/${yQuota}`;
    };
    const otherMonthDays =
      employeeMonthSummary.byType.HALF_DAY +
      employeeMonthSummary.byType.SHORT +
      employeeMonthSummary.byType.PARENTAL +
      employeeMonthSummary.byType.CUSTOM;

    const boxes = [
      { label: 'Total Month', val: `${formatDaysNum(employeeMonthSummary.approvedDays)} d`, sub: `${employeeMonthlyRecords.length} entries` },
      { label: 'Casual (CL)', val: `${formatDaysNum(employeeMonthSummary.byType.CASUAL)} d`, sub: fmtBoxSub(employeeMonthSummary.byType.CASUAL, emp.monthlyCasualQuota, employeeMonthSummary.ytd.CASUAL, emp.casualQuota) },
      { label: 'Sick (SL)', val: `${formatDaysNum(employeeMonthSummary.byType.SICK)} d`, sub: fmtBoxSub(employeeMonthSummary.byType.SICK, emp.monthlySickQuota, employeeMonthSummary.ytd.SICK, emp.sickQuota) },
      { label: 'Earned (EL)', val: `${formatDaysNum(employeeMonthSummary.byType.EARNED)} d`, sub: fmtBoxSub(employeeMonthSummary.byType.EARNED, emp.monthlyEarnedQuota, employeeMonthSummary.ytd.EARNED, emp.earnedQuota) },
      { label: 'Duty (OD)', val: `${formatDaysNum(employeeMonthSummary.byType.DUTY)} d`, sub: fmtBoxSub(employeeMonthSummary.byType.DUTY, emp.monthlyDutyQuota, employeeMonthSummary.ytd.DUTY, emp.dutyQuota) },
      { label: 'Other / LWP', val: `${formatDaysNum(otherMonthDays + employeeMonthSummary.byType.UNPAID)} d`, sub: fmtBoxSub(otherMonthDays, emp.monthlyOtherQuota, employeeMonthSummary.ytd.OTHER, emp.otherQuota) },
    ];
    const boxW = (pageW - 28 - 10) / 3;
    boxes.forEach((b, idx) => {
      const col = idx % 3;
      const row = Math.floor(idx / 3);
      const bx = 14 + col * (boxW + 5);
      const by = y + row * 17;
      doc.setFillColor(248, 250, 252);
      doc.setDrawColor(203, 213, 225);
      doc.roundedRect(bx, by, boxW, 14.5, 1.5, 1.5, 'FD');
      doc.setFontSize(7.5);
      doc.setTextColor(100, 116, 139);
      doc.setFont('helvetica', 'bold');
      doc.text(b.label.toUpperCase(), bx + 3, by + 4.5);
      doc.setFontSize(10.5);
      doc.setTextColor(30, 41, 59);
      doc.text(b.val, bx + 3, by + 10);
      doc.setFontSize(7);
      doc.setFont('helvetica', 'normal');
      doc.setTextColor(100, 116, 139);
      doc.text(b.sub, bx + boxW - 3, by + 10, { align: 'right' });
    });

    y += 40;
    doc.setFontSize(10);
    doc.setFont('helvetica', 'bold');
    doc.setTextColor(15, 23, 42);
    doc.text('Chronological Leave Record', 14, y);
    y += 4;

    // Table Header
    doc.setFillColor(30, 27, 75);
    doc.rect(14, y, pageW - 28, 7.5, 'F');
    doc.setTextColor(255, 255, 255);
    doc.setFontSize(8);
    doc.text('#', 16, y + 5);
    doc.text('From - To Date', 24, y + 5);
    doc.text('Leave Type', 68, y + 5);
    doc.text('Days', 105, y + 5);
    doc.text('Reason / Covering', 120, y + 5);
    doc.text('Status', pageW - 16, y + 5, { align: 'right' });
    y += 7.5;

    if (employeeMonthlyRecords.length === 0) {
      doc.setTextColor(100, 116, 139);
      doc.setFont('helvetica', 'italic');
      doc.setFontSize(9);
      doc.text(`No leave applications recorded for ${emp.name} in ${monthLabel} (100% Present).`, 16, y + 8);
      y += 14;
    } else {
      employeeMonthlyRecords.forEach(({ record, monthDays }, i) => {
        if (y > 260) {
          doc.addPage();
          y = 18;
        }
        const meta = getLeaveMeta(record.leaveType, record.customTypeLabel);
        const reasonStr = `${record.reason}${record.relieverName ? ` (Reliever: ${record.relieverName})` : ''}`;
        const wrappedReason = doc.splitTextToSize(reasonStr, 54);
        const rowH = Math.max(8, wrappedReason.length * 4 + 3);
        if (i % 2 === 0) {
          doc.setFillColor(248, 250, 252);
          doc.rect(14, y, pageW - 28, rowH, 'F');
        }
        doc.setDrawColor(226, 232, 240);
        doc.line(14, y + rowH, pageW - 14, y + rowH);

        doc.setTextColor(51, 65, 85);
        doc.setFont('helvetica', 'normal');
        doc.setFontSize(8);
        doc.text(String(i + 1), 16, y + 5);
        const dateRange = record.fromDate === record.toDate ? record.fromDate : `${record.fromDate} → ${record.toDate}`;
        doc.text(dateRange, 24, y + 5);
        doc.setFont('helvetica', 'bold');
        doc.text(`${meta.shortCode} - ${meta.displayLabel.slice(0, 18)}`, 68, y + 5);
        doc.setFont('helvetica', 'normal');
        doc.text(formatDaysNum(monthDays), 106, y + 5);
        doc.text(wrappedReason, 120, y + 4.5);
        doc.setFont('helvetica', 'bold');
        doc.text(record.status, pageW - 16, y + 5, { align: 'right' });
        y += rowH;
      });
    }

    // Footer Signatory
    const sigY = Math.max(y + 18, 255);
    doc.setDrawColor(148, 163, 184);
    doc.line(14, sigY, 70, sigY);
    doc.line(pageW - 72, sigY, pageW - 14, sigY);
    doc.setFontSize(8);
    doc.setTextColor(71, 85, 105);
    doc.setFont('helvetica', 'normal');
    doc.text('Employee Signature', 14, sigY + 4.5);
    doc.setFont('helvetica', 'bold');
    doc.text(store.org.signatoryName, pageW - 14, sigY + 4.5, { align: 'right' });
    doc.setFont('helvetica', 'normal');
    doc.text(store.org.signatoryTitle, pageW - 14, sigY + 8.5, { align: 'right' });

    const lines = employeeMonthlyRecords.map(({ record, monthDays }, idx) => {
      const m = getLeaveMeta(record.leaveType, record.customTypeLabel);
      const dt = record.fromDate === record.toDate ? record.fromDate : `${record.fromDate} to ${record.toDate}`;
      return `${idx + 1}. ${dt} | ${m.displayLabel} (${formatDaysNum(monthDays)}d) [${record.status}] - ${record.reason}`;
    });

    const summaryText = [
      `*${store.org.name}*`,
      `📄 *Leave Record — ${monthLabel}*`,
      `👤 *${emp.name}* (${emp.designation}, ${emp.department})`,
      `📊 Total Approved: *${formatDaysNum(employeeMonthSummary.approvedDays)} days*`,
      `• Casual: ${formatDaysNum(employeeMonthSummary.byType.CASUAL)}d (${fmtBoxSub(employeeMonthSummary.byType.CASUAL, emp.monthlyCasualQuota, employeeMonthSummary.ytd.CASUAL, emp.casualQuota)})`,
      `• Sick: ${formatDaysNum(employeeMonthSummary.byType.SICK)}d (${fmtBoxSub(employeeMonthSummary.byType.SICK, emp.monthlySickQuota, employeeMonthSummary.ytd.SICK, emp.sickQuota)})`,
      `• Earned: ${formatDaysNum(employeeMonthSummary.byType.EARNED)}d (${fmtBoxSub(employeeMonthSummary.byType.EARNED, emp.monthlyEarnedQuota, employeeMonthSummary.ytd.EARNED, emp.earnedQuota)})`,
      employeeMonthSummary.byType.DUTY > 0
        ? `• Duty: ${formatDaysNum(employeeMonthSummary.byType.DUTY)}d (${fmtBoxSub(employeeMonthSummary.byType.DUTY, emp.monthlyDutyQuota, employeeMonthSummary.ytd.DUTY, emp.dutyQuota)})`
        : '',
      otherMonthDays + employeeMonthSummary.byType.UNPAID > 0
        ? `• Other/LWP: ${formatDaysNum(otherMonthDays + employeeMonthSummary.byType.UNPAID)}d (${fmtBoxSub(otherMonthDays, emp.monthlyOtherQuota, employeeMonthSummary.ytd.OTHER, emp.otherQuota)})`
        : '',
      '',
      ...(lines.length ? ['*Details:*', ...lines] : ['✅ Full attendance (0 leaves recorded this month).']),
      '',
      `_Issued by ${store.org.signatoryName} (${store.org.signatoryTitle})_`,
    ].filter(Boolean).join('\n');

    const safeEmp = emp.name.replace(/[^a-zA-Z0-9]+/g, '_');
    const fileName = `Leave_Report_${safeEmp}_${MONTH_NAMES[selectedMonth - 1]}_${selectedYear}.pdf`;
    return { blob: doc.output('blob'), fileName, summaryText };
  };

  const buildOrgMonthlyPdf = (): { blob: Blob; fileName: string; summaryText: string } => {
    const doc = new jsPDF({ orientation: 'portrait', unit: 'mm', format: 'a4' });
    const monthLabel = `${MONTH_NAMES[selectedMonth - 1]} ${selectedYear}`;
    const pageW = doc.internal.pageSize.getWidth();

    drawPdfOrgHeader(doc, pageW, 28, [30, 27, 75], `ORGANIZATION MONTHLY LEAVE REGISTER — ${monthLabel.toUpperCase()}`);

    let y = 36;
    doc.setFillColor(76, 29, 149);
    doc.rect(14, y, pageW - 28, 7.5, 'F');
    doc.setTextColor(255, 255, 255);
    doc.setFontSize(7.8);
    doc.text('Employee & Designation', 16, y + 5);
    doc.text('CL', 102, y + 5, { align: 'right' });
    doc.text('SL', 117, y + 5, { align: 'right' });
    doc.text('EL', 132, y + 5, { align: 'right' });
    doc.text('OD/HD', 150, y + 5, { align: 'right' });
    doc.text('LWP/Ot', 170, y + 5, { align: 'right' });
    doc.text('Total', pageW - 16, y + 5, { align: 'right' });
    y += 7.5;

    let grandTotal = 0;
    orgMonthlyRows.forEach((row, i) => {
      if (y > 265) { doc.addPage(); y = 18; }
      grandTotal += row.total;
      if (i % 2 === 0) {
        doc.setFillColor(248, 250, 252);
        doc.rect(14, y, pageW - 28, 9, 'F');
      }
      doc.setDrawColor(226, 232, 240);
      doc.line(14, y + 9, pageW - 14, y + 9);
      doc.setTextColor(15, 23, 42);
      doc.setFontSize(8);
      doc.setFont('helvetica', 'bold');
      doc.text(`${row.emp.name} (${row.emp.empCode})`, 16, y + 4);
      doc.setFont('helvetica', 'normal');
      doc.setFontSize(7);
      doc.setTextColor(100, 116, 139);
      doc.text(`${row.emp.designation} • ${row.emp.department}`, 16, y + 7.5);

      doc.setFontSize(8);
      doc.setTextColor(30, 41, 59);
      doc.text(formatDaysNum(row.cl), 102, y + 5.5, { align: 'right' });
      doc.text(formatDaysNum(row.sl), 117, y + 5.5, { align: 'right' });
      doc.text(formatDaysNum(row.el), 132, y + 5.5, { align: 'right' });
      doc.text(formatDaysNum(row.od + row.hd), 150, y + 5.5, { align: 'right' });
      doc.text(formatDaysNum(row.lwp + row.other), 170, y + 5.5, { align: 'right' });
      doc.setFont('helvetica', 'bold');
      doc.text(`${formatDaysNum(row.total)}d`, pageW - 16, y + 5.5, { align: 'right' });
      y += 9;
    });

    y += 8;
    doc.setFontSize(9.5);
    doc.setFont('helvetica', 'bold');
    doc.setTextColor(76, 29, 149);
    doc.text(`Total Staff: ${orgMonthlyRows.length}   |   Grand Total Leave Days (${monthLabel}): ${formatDaysNum(grandTotal)} days`, 14, y);

    const summaryLines = orgMonthlyRows
      .filter((r) => r.total > 0)
      .map((r) => `• *${r.emp.name}* (${r.emp.designation}): ${formatDaysNum(r.total)}d [CL:${formatDaysNum(r.cl)} SL:${formatDaysNum(r.sl)} EL:${formatDaysNum(r.el)}]`);

    const summaryText = [
      `*${store.org.name}*`,
      `📋 *Organization Leave Register — ${monthLabel}*`,
      `👥 Total Staff: ${orgMonthlyRows.length} | Total Approved Leave Days: *${formatDaysNum(grandTotal)}d*`,
      '',
      ...(summaryLines.length ? summaryLines : ['✅ Zero leave days recorded in this month.']),
      '',
      `_Generated via ${store.org.signatoryName}_`,
    ].join('\n');

    const fileName = `Org_Leave_Register_${MONTH_NAMES[selectedMonth - 1]}_${selectedYear}.pdf`;
    return { blob: doc.output('blob'), fileName, summaryText };
  };

  const buildSingleSlipPdf = (rec: LeaveRecord): { blob: Blob; fileName: string; summaryText: string } => {
    const doc = new jsPDF({ orientation: 'portrait', unit: 'mm', format: 'a4' });
    const meta = getLeaveMeta(rec.leaveType, rec.customTypeLabel);
    const pageW = doc.internal.pageSize.getWidth();
    const pageH = doc.internal.pageSize.getHeight();

    const slipHeading =
      rec.status === 'APPROVED'
        ? 'LEAVE APPROVAL SLIP'
        : rec.status === 'REJECTED'
        ? 'LEAVE REJECTION SLIP'
        : rec.status === 'CANCELLED'
        ? 'LEAVE CANCELLATION SLIP'
        : 'EMPLOYEE LEAVE APPLICATION SLIP';

    drawPdfOrgHeader(doc, pageW, 29, [76, 29, 149], slipHeading);

    const linkedEmp = store.employees.find((e) => e.id === rec.employeeId);
    const recYear = Number(rec.fromDate.slice(0, 4)) || selectedYear;
    const recMonth = Number(rec.fromDate.slice(5, 7)) || selectedMonth;
    const monthLabel = MONTH_NAMES[Math.max(0, Math.min(11, recMonth - 1))];
    const monthShort = monthLabel.slice(0, 3);
    const policyMode = store.org.quotaPolicyMode || 'BOTH';
    const showM = policyMode === 'MONTHLY' || policyMode === 'BOTH';
    const showY = policyMode === 'YEARLY' || policyMode === 'BOTH';
    const quotaOverview = linkedEmp
      ? computeEmployeeQuotaOverview(linkedEmp, store.leaves, recYear, recMonth)
      : null;
    const appliedBucket = getQuotaBucketForLeaveType(rec.leaveType);
    const appliedStat = quotaOverview ? quotaOverview.buckets[appliedBucket] : null;

    // Decision Status Banner
    let y = 32;
    const statusStyle: Record<
      LeaveStatus,
      { fill: [number, number, number]; border: [number, number, number]; text: [number, number, number]; label: string; note: string }
    > = {
      APPROVED: {
        fill: [220, 252, 231],
        border: [16, 185, 129],
        text: [6, 95, 70],
        label: 'STATUS: APPROVED',
        note: `Sanctioned by ${rec.approvedBy || store.org.signatoryName}`,
      },
      REJECTED: {
        fill: [255, 228, 230],
        border: [244, 63, 94],
        text: [159, 18, 57],
        label: 'STATUS: REJECTED',
        note: `Reviewed by ${rec.approvedBy || store.org.signatoryName} • Does not deduct quota`,
      },
      PENDING: {
        fill: [254, 243, 199],
        border: [245, 158, 11],
        text: [146, 64, 14],
        label: 'STATUS: PENDING APPROVAL',
        note: `Awaiting review by ${store.org.signatoryName}`,
      },
      CANCELLED: {
        fill: [241, 245, 249],
        border: [148, 163, 184],
        text: [51, 65, 85],
        label: 'STATUS: CANCELLED',
        note: 'Cancelled • Does not deduct quota',
      },
    };
    const st = statusStyle[rec.status];
    doc.setFillColor(...st.fill);
    doc.setDrawColor(...st.border);
    doc.setLineWidth(0.5);
    doc.roundedRect(14, y, pageW - 28, 12, 2, 2, 'FD');
    doc.setLineWidth(0.2);

    doc.setTextColor(...st.text);
    doc.setFontSize(10.5);
    doc.setFont('helvetica', 'bold');
    doc.text(st.label, 18, y + 5.2);
    doc.setFontSize(8);
    doc.setFont('helvetica', 'normal');
    doc.text(st.note, 18, y + 9.6);

    doc.setFontSize(8);
    doc.setFont('helvetica', 'bold');
    doc.text(`Slip #${rec.id.slice(-6).toUpperCase()}`, pageW - 18, y + 5.2, { align: 'right' });
    doc.setFont('helvetica', 'normal');
    doc.text(`Applied: ${rec.appliedDate}`, pageW - 18, y + 9.6, { align: 'right' });

    y += 15;

    // Application Details Table
    const rows: [string, string][] = [
      ['Employee Name', rec.employeeName],
      ['Designation / Dept', `${rec.designation}  •  ${rec.department}`],
      ['Leave Type', `${meta.displayLabel} (${meta.shortCode})`],
      ['Duration / Dates', rec.fromDate === rec.toDate ? rec.fromDate : `${rec.fromDate} to ${rec.toDate}`],
      ['Total Leave Days', `${formatDaysNum(rec.days)} Day(s)`],
      ['Reliever / Covering', rec.relieverName || 'None assigned'],
      ['Reason / Remarks', rec.reason || '—'],
      ['Approval Decision', `${rec.status}  —  ${rec.approvedBy || store.org.signatoryName}`],
    ];

    rows.forEach(([k, v], i) => {
      const wrapped = doc.splitTextToSize(String(v), pageW - 90).slice(0, 3) as string[];
      const rowH = Math.max(8, wrapped.length * 4.2 + 3.6);
      if (i % 2 === 0) {
        doc.setFillColor(248, 250, 252);
        doc.rect(14, y, pageW - 28, rowH, 'F');
      }
      doc.setDrawColor(226, 232, 240);
      doc.rect(14, y, pageW - 28, rowH);
      doc.setFontSize(8.5);
      doc.setFont('helvetica', 'bold');
      doc.setTextColor(71, 85, 105);
      doc.text(k, 18, y + 5.4);
      doc.setFont('helvetica', 'normal');
      doc.setTextColor(15, 23, 42);
      doc.text(wrapped, 68, y + 5.4);
      y += rowH;
    });

    // Helper strings for applied quota & full quota breakdown (shared with WhatsApp summary)
    const formatQuotaLine = (used: number, limit: number | null, rem: number | null, prefix: string): string => {
      if (limit === null) return `${prefix}: ${formatDaysNum(used)}d logged (No cap)`;
      if (rem !== null && rem < 0) {
        return `${prefix}: ${formatDaysNum(used)}/${formatDaysNum(limit)}d used (OVER QUOTA by ${formatDaysNum(Math.abs(rem))}d)`;
      }
      if (rem === 0) {
        return `${prefix}: ${formatDaysNum(used)}/${formatDaysNum(limit)}d used (0d left — QUOTA COMPLETED)`;
      }
      return `${prefix}: ${formatDaysNum(used)}/${formatDaysNum(limit)}d used (${formatDaysNum(rem ?? 0)}d remaining)`;
    };

    const appliedMonthStatusStr =
      appliedStat && showM
        ? formatQuotaLine(appliedStat.monthlyApproved, appliedStat.monthlyQuota, appliedStat.monthlyRemaining, `${monthShort} ${recYear}`)
        : '';
    const appliedYearStatusStr =
      appliedStat && showY
        ? formatQuotaLine(appliedStat.approved, appliedStat.quota, appliedStat.remaining, `Year ${recYear}`)
        : '';

    // Employee Quota Status & Full Leave Allowance Breakdown on PDF
    if (quotaOverview && appliedStat) {
      y += 5;
      doc.setFillColor(76, 29, 149);
      doc.roundedRect(14, y, pageW - 28, 7, 1.5, 1.5, 'F');
      doc.setTextColor(255, 255, 255);
      doc.setFontSize(8.5);
      doc.setFont('helvetica', 'bold');
      const quotaHeaderScope =
        policyMode === 'MONTHLY'
          ? `${monthLabel.toUpperCase()} ${recYear} QUOTA`
          : policyMode === 'YEARLY'
          ? `ANNUAL ${recYear} QUOTA`
          : `${monthLabel.toUpperCase()} & ANNUAL ${recYear} QUOTA`;
      doc.text(`EMPLOYEE LEAVE QUOTA STATUS — ${quotaHeaderScope}`, 18, y + 4.8);
      y += 9;

      // Applied Category Highlight Box
      const isMonthDone = showM && appliedStat.monthlyRemaining !== null && appliedStat.monthlyRemaining <= 0;
      const isYearDone = showY && appliedStat.remaining !== null && appliedStat.remaining <= 0;
      const isOverAny =
        (showM && appliedStat.monthlyRemaining !== null && appliedStat.monthlyRemaining < 0) ||
        (showY && appliedStat.remaining !== null && appliedStat.remaining < 0);
      const isQuotaAlert = isMonthDone || isYearDone || isOverAny;

      const alertFill: [number, number, number] = isOverAny
        ? [255, 228, 230]
        : isQuotaAlert
        ? [254, 243, 199]
        : [245, 243, 255];
      const alertBorder: [number, number, number] = isOverAny
        ? [244, 63, 94]
        : isQuotaAlert
        ? [245, 158, 11]
        : [139, 92, 246];
      const alertText: [number, number, number] = isOverAny
        ? [159, 18, 57]
        : isQuotaAlert
        ? [146, 64, 14]
        : [76, 29, 149];

      const boxLines: string[] = [];
      if (appliedMonthStatusStr) boxLines.push(appliedMonthStatusStr);
      if (appliedYearStatusStr) boxLines.push(appliedYearStatusStr);
      if (rec.status === 'PENDING' && appliedStat.monthlyQuota !== null && showM) {
        const projM = Math.round((appliedStat.monthlyApproved + rec.days) * 10) / 10;
        const projMRem = Math.round((appliedStat.monthlyQuota - projM) * 10) / 10;
        boxLines.push(
          projMRem < 0
            ? `If approved: ${formatDaysNum(projM)}/${formatDaysNum(appliedStat.monthlyQuota)}d in ${monthShort} (Exceeds monthly limit by ${formatDaysNum(Math.abs(projMRem))}d)`
            : `If approved: ${formatDaysNum(projM)}/${formatDaysNum(appliedStat.monthlyQuota)}d in ${monthShort} (${formatDaysNum(projMRem)}d left)`
        );
      } else if (rec.status === 'REJECTED') {
        boxLines.push('Application was REJECTED — approved quota balance above remains unchanged.');
      }

      const alertH = 7.5 + boxLines.length * 4.3;
      doc.setFillColor(...alertFill);
      doc.setDrawColor(...alertBorder);
      doc.roundedRect(14, y, pageW - 28, alertH, 1.5, 1.5, 'FD');
      doc.setTextColor(...alertText);
      doc.setFontSize(8.5);
      doc.setFont('helvetica', 'bold');
      const alertTitle = isOverAny
        ? `${appliedStat.label} Balance — OVER QUOTA LIMIT`
        : isQuotaAlert
        ? `${appliedStat.label} Balance — QUOTA COMPLETED / LIMIT REACHED`
        : `${appliedStat.label} Balance — Within Permitted Quota`;
      doc.text(alertTitle, 18, y + 4.8);
      doc.setFont('helvetica', 'normal');
      doc.setFontSize(8);
      boxLines.forEach((line, idx) => {
        doc.text(line, 18, y + 9.3 + idx * 4.3);
      });
      y += alertH + 3;

      // Full Employee Quota Breakdown Table across all 5 categories
      const quotaBucketKeys: QuotaBucketKey[] = ['CASUAL', 'SICK', 'EARNED', 'DUTY', 'OTHER'];
      const fmtRemCell = (rem: number | null, limit: number | null) => {
        if (limit === null || rem === null) return '—';
        if (rem < 0) return `Over ${formatDaysNum(Math.abs(rem))}d`;
        if (rem === 0) return '0d (Full)';
        return `${formatDaysNum(rem)}d`;
      };

      const qHead: string[] = ['Leave Category'];
      if (showM) qHead.push(`${monthShort} Quota`, `${monthShort} Used`, `${monthShort} Left`);
      if (showY) qHead.push(`${recYear} Quota`, `${recYear} Used`, `${recYear} Left`);

      const tableX = 14;
      const tableW = pageW - 28; // 182mm on A4
      const catColW = 46;
      const numColsCount = qHead.length - 1;
      const numColW = numColsCount > 0 ? (tableW - catColW) / numColsCount : 22;
      const colWidths = [catColW, ...Array(numColsCount).fill(numColW)];
      const colStarts: number[] = [];
      let cx = tableX;
      colWidths.forEach((w) => {
        colStarts.push(cx);
        cx += w;
      });

      // Header row
      const headH = 7;
      doc.setFillColor(241, 245, 249);
      doc.setDrawColor(203, 213, 225);
      doc.rect(tableX, y, tableW, headH, 'FD');
      doc.setFontSize(7.6);
      doc.setFont('helvetica', 'bold');
      doc.setTextColor(51, 65, 85);
      qHead.forEach((hText, colIdx) => {
        if (colIdx === 0) {
          doc.text(hText, colStarts[colIdx] + 2.5, y + 4.8);
        } else {
          doc.text(hText, colStarts[colIdx] + colWidths[colIdx] / 2, y + 4.8, { align: 'center' });
        }
      });
      y += headH;

      // Body rows
      const rowH = 6.8;
      quotaBucketKeys.forEach((bk, rowIdx) => {
        const s = quotaOverview.buckets[bk];
        const isAppliedRow = bk === appliedBucket;
        const cells: string[] = [isAppliedRow ? `${s.label} *` : s.label];
        if (showM) {
          cells.push(
            s.monthlyQuota !== null ? `${formatDaysNum(s.monthlyQuota)}d` : '-',
            `${formatDaysNum(s.monthlyApproved)}d`,
            fmtRemCell(s.monthlyRemaining, s.monthlyQuota)
          );
        }
        if (showY) {
          cells.push(
            s.quota !== null ? `${formatDaysNum(s.quota)}d` : '-',
            `${formatDaysNum(s.approved)}d`,
            fmtRemCell(s.remaining, s.quota)
          );
        }

        if (isAppliedRow) {
          doc.setFillColor(245, 243, 255);
          doc.rect(tableX, y, tableW, rowH, 'F');
        } else if (rowIdx % 2 === 1) {
          doc.setFillColor(248, 250, 252);
          doc.rect(tableX, y, tableW, rowH, 'F');
        }
        doc.setDrawColor(226, 232, 240);
        doc.rect(tableX, y, tableW, rowH);
        for (let c = 1; c < colStarts.length; c++) {
          doc.line(colStarts[c], y, colStarts[c], y + rowH);
        }

        doc.setFontSize(7.8);
        cells.forEach((val, colIdx) => {
          const isOverCell = val.startsWith('Over ');
          const isFullCell = val === '0d (Full)';
          if (isOverCell) {
            doc.setTextColor(190, 18, 60);
            doc.setFont('helvetica', 'bold');
          } else if (isFullCell) {
            doc.setTextColor(180, 83, 9);
            doc.setFont('helvetica', 'bold');
          } else if (isAppliedRow) {
            doc.setTextColor(76, 29, 149);
            doc.setFont('helvetica', 'bold');
          } else {
            doc.setTextColor(30, 41, 59);
            doc.setFont('helvetica', colIdx === 0 ? 'bold' : 'normal');
          }
          if (colIdx === 0) {
            doc.text(val, colStarts[colIdx] + 2.5, y + 4.7);
          } else {
            doc.text(val, colStarts[colIdx] + colWidths[colIdx] / 2, y + 4.7, { align: 'center' });
          }
        });
        y += rowH;
      });

      y += 4.5;
      doc.setFontSize(7.5);
      doc.setFont('helvetica', 'normal');
      doc.setTextColor(100, 116, 139);
      const unpaidUsed = quotaOverview.buckets.UNPAID.approved;
      const summaryParts: string[] = [];
      if (showM) summaryParts.push(`${monthShort} Approved Total: ${formatDaysNum(quotaOverview.totalMonthApproved)}d`);
      if (showY) summaryParts.push(`${recYear} Approved Total: ${formatDaysNum(quotaOverview.totalApproved)}d`);
      if (unpaidUsed > 0) summaryParts.push(`Unpaid (LWP) ${recYear}: ${formatDaysNum(unpaidUsed)}d`);
      summaryParts.push('* = Applied Leave Category');
      doc.text(summaryParts.join('  |  '), 14, y);
    }

    const sigY = Math.min(pageH - 18, Math.max(y + 18, 252));
    doc.setDrawColor(148, 163, 184);
    doc.line(14, sigY, 72, sigY);
    doc.line(pageW - 76, sigY, pageW - 14, sigY);
    doc.setFontSize(8.2);
    doc.setTextColor(71, 85, 105);
    doc.text('Applicant Signature', 14, sigY + 4.8);
    doc.text(`${store.org.signatoryName} (${store.org.signatoryTitle})`, pageW - 14, sigY + 4.8, { align: 'right' });

    const statusEmoji =
      rec.status === 'APPROVED' ? '✅' : rec.status === 'REJECTED' ? '❌' : rec.status === 'CANCELLED' ? '🚫' : '⏳';
    const waLines: string[] = [
      `*${store.org.name}*${store.org.category ? ` (${store.org.category})` : ''}`,
      `${statusEmoji} *LEAVE ${rec.status} SLIP* (#${rec.id.slice(-6).toUpperCase()})`,
      `👤 *${rec.employeeName}* (${rec.designation} • ${rec.department})`,
      `🏷 Type: *${meta.displayLabel} (${meta.shortCode})*`,
      `📅 Dates: ${rec.fromDate === rec.toDate ? rec.fromDate : `${rec.fromDate} → ${rec.toDate}`} (*${formatDaysNum(rec.days)}d*)`,
      `📝 Reason: ${rec.reason}`,
      `🏛 Reviewed By: ${rec.approvedBy || store.org.signatoryName}`,
    ];

    if (quotaOverview && appliedStat) {
      waLines.push('');
      waLines.push(`📊 *${appliedStat.label} Quota Status:*`);
      if (appliedMonthStatusStr) waLines.push(`• ${appliedMonthStatusStr}`);
      if (appliedYearStatusStr) waLines.push(`• ${appliedYearStatusStr}`);
      if (rec.status === 'REJECTED') {
        waLines.push('_(Rejected leave does not deduct from employee quota)_');
      }

      const compactBuckets = (['CASUAL', 'SICK', 'EARNED', 'DUTY', 'OTHER'] as QuotaBucketKey[]).map((bk) => {
        const s = quotaOverview.buckets[bk];
        const parts: string[] = [];
        if (showM && s.monthlyQuota !== null) {
          parts.push(`${monthShort}: ${formatDaysNum(s.monthlyApproved)}/${formatDaysNum(s.monthlyQuota)}d (${formatDaysNum(s.monthlyRemaining ?? 0)}d left)`);
        }
        if (showY && s.quota !== null) {
          parts.push(`${recYear}: ${formatDaysNum(s.approved)}/${formatDaysNum(s.quota)}d (${formatDaysNum(s.remaining ?? 0)}d left)`);
        }
        return `• ${s.label}: ${parts.join(' | ')}`;
      });
      waLines.push('');
      waLines.push(`📋 *Employee Complete Quota Balance:*`);
      waLines.push(...compactBuckets);
    }

    const summaryText = waLines.join('\n');
    const safeName = rec.employeeName.replace(/[^a-zA-Z0-9]+/g, '_');
    const fileName = `Leave_Slip_${rec.status}_${safeName}_${rec.fromDate}.pdf`;
    return { blob: doc.output('blob'), fileName, summaryText };
  };

  const openShareFlow = async (title: string, generated: { blob: Blob; fileName: string; summaryText: string }, defaultPhone = '') => {
    // Try native Web Share API with file attachment first when supported (e.g., Chrome Android / mobile)
    const file = new File([generated.blob], generated.fileName, { type: 'application/pdf' });
    const navAny = navigator as Navigator & { canShare?: (d: ShareData) => boolean };
    if (typeof navAny.share === 'function' && typeof navAny.canShare === 'function' && navAny.canShare({ files: [file] })) {
      try {
        await navAny.share({
          title,
          text: generated.summaryText,
          files: [file],
        });
        showToast('Shared PDF via device share sheet');
        return;
      } catch (err) {
        if ((err as Error)?.name === 'AbortError') return;
        // Fallback to modal below if canceled or unsupported on desktop browser
      }
    }

    setShareTargetPhone(defaultPhone);
    setSharePayload({
      title,
      fileName: generated.fileName,
      pdfBlob: generated.blob,
      whatsappText: generated.summaryText,
      defaultPhone,
    });
  };

  const cleanWaPhone = shareTargetPhone.replace(/[^\d]/g, '');
  const waHref = sharePayload
    ? `https://wa.me/${cleanWaPhone}?text=${encodeURIComponent(sharePayload.whatsappText)}`
    : '#';

  return (
    <div className="space-y-4 pb-8">
      {/* Top Organization Banner */}
      <div className="rounded-3xl bg-linear-to-br from-[#4C1D95] via-[#6D28D9] to-[#4338CA] text-white p-4 shadow-lg border border-violet-400/30">
        <div className="flex items-start justify-between gap-3">
          <div className="flex items-start gap-3 min-w-0">
            {store.org.logoDataUrl && (
              <div className="w-11 h-11 rounded-2xl bg-white p-1 shadow-sm shrink-0 flex items-center justify-center overflow-hidden">
                <img
                  src={store.org.logoDataUrl}
                  alt={`${store.org.name} Logo`}
                  className="w-full h-full object-contain"
                />
              </div>
            )}
            <div className="min-w-0">
              <div className="flex items-center gap-2 flex-wrap">
                <span className="px-2 py-0.5 rounded-md bg-amber-400 text-slate-950 text-[10px] font-black tracking-wide">
                  LEAVE MANAGER PRO
                </span>
                <span className="px-2 py-0.5 rounded-md bg-white/15 text-violet-100 text-[10px] font-semibold">
                  {store.org.category}
                </span>
              </div>
              <h2 className="text-lg sm:text-xl font-extrabold truncate mt-1.5">{store.org.name}</h2>
              <p className="text-xs text-violet-100/85 truncate">
                {store.org.address} • Authority: {store.org.signatoryName}
              </p>
            </div>
          </div>
          <button
            onClick={() => openNewLeaveModal()}
            className="px-3.5 py-2.5 rounded-2xl bg-amber-400 hover:bg-amber-300 text-slate-950 font-extrabold text-xs flex items-center gap-1.5 shadow-md shrink-0 transition"
          >
            <Plus className="w-4 h-4" />
            Record Leave
          </button>
        </div>

        {/* Live Stats Strip */}
        <div className="grid grid-cols-3 gap-2 mt-3.5">
          <div className="rounded-2xl bg-white/10 px-3 py-2 backdrop-blur-xs">
            <div className="text-[10px] text-violet-200 uppercase font-bold">Total Staff</div>
            <div className="text-base font-black tabular-nums">{store.employees.length}</div>
          </div>
          <div className="rounded-2xl bg-white/10 px-3 py-2 backdrop-blur-xs">
            <div className="text-[10px] text-violet-200 uppercase font-bold">On Leave Today</div>
            <div className="text-base font-black tabular-nums">{todayLeaves.length}</div>
          </div>
          <div className="rounded-2xl bg-white/10 px-3 py-2 backdrop-blur-xs">
            <div className="text-[10px] text-violet-200 uppercase font-bold">Pending</div>
            <div className="text-base font-black tabular-nums text-amber-300">{pendingCount}</div>
          </div>
        </div>
      </div>

      {/* Onboarding Quick Sample Banner if Empty */}
      {store.employees.length === 0 && (
        <div className="rounded-2xl bg-amber-50 dark:bg-amber-950/30 border border-amber-200 dark:border-amber-800/50 p-3.5 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div>
            <p className="text-xs font-bold text-amber-900 dark:text-amber-200">
              Start by adding employees or load a demo organization template
            </p>
            <p className="text-[11px] text-amber-700 dark:text-amber-300/80 mt-0.5">
              Works for Hospitals, Schools, Offices, Shops & Govt Departments.
            </p>
          </div>
          <div className="flex items-center gap-2 shrink-0">
            <button
              onClick={() => {
                const sample = getDemoSampleData();
                setStore(sample);
                setSelectedEmployeeId(sample.employees[0].id);
                showToast('Loaded sample organization & staff leave records');
              }}
              className="px-3 py-1.5 rounded-xl bg-amber-500 hover:bg-amber-600 text-slate-950 font-bold text-xs flex items-center gap-1"
            >
              <Sparkles className="w-3.5 h-3.5" />
              Load Sample Org
            </button>
            <button
              onClick={openNewEmployeeModal}
              className="px-3 py-1.5 rounded-xl bg-violet-600 hover:bg-violet-700 text-white font-bold text-xs flex items-center gap-1"
            >
              <UserPlus className="w-3.5 h-3.5" />
              Add Staff
            </button>
          </div>
        </div>
      )}

      {/* 5 Mini-App Navigation Tabs */}
      <div className="grid grid-cols-5 gap-1 p-1 rounded-2xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 shadow-xs">
        {(
          [
            { id: 'DAILY', label: 'Daily Log', icon: ClipboardList },
            { id: 'CALENDAR', label: 'Calendar', icon: Calendar },
            { id: 'EMPLOYEE_MONTH', label: 'Employee', icon: FileText },
            { id: 'ORG_MONTH', label: 'Monthly', icon: BarChart3 },
            { id: 'STAFF_ORG', label: 'Staff & Org', icon: Building2 },
          ] as const
        ).map((tab) => {
          const IconComp = tab.icon;
          const active = activeTab === tab.id;
          return (
            <button
              key={tab.id}
              onClick={() => setActiveTab(tab.id)}
              className={`py-2 px-1 rounded-xl text-[10.5px] sm:text-[11px] font-bold flex flex-col sm:flex-row items-center justify-center gap-1 transition ${
                active
                  ? 'bg-violet-600 text-white shadow-sm'
                  : 'text-slate-600 dark:text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-800'
              }`}
            >
              <IconComp className="w-3.5 h-3.5 shrink-0" />
              <span className="truncate">{tab.label}</span>
            </button>
          );
        })}
      </div>

      {/* =====================================================================
          TAB 1: DAILY LEAVE REGISTER
         ===================================================================== */}
      {activeTab === 'DAILY' && (
        <div className="space-y-3">
          {/* Search & Filters */}
          <div className="rounded-2xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 p-3 space-y-2.5">
            <div className="relative">
              <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
              <input
                type="text"
                value={dailySearch}
                onChange={(e) => setDailySearch(e.target.value)}
                placeholder="Search employee name, designation, dept, reason..."
                className="w-full pl-9 pr-8 py-2 rounded-xl bg-slate-50 dark:bg-slate-800/70 border border-slate-200 dark:border-slate-700 text-xs outline-hidden focus:ring-2 focus:ring-violet-500"
              />
              {dailySearch && (
                <button onClick={() => setDailySearch('')} className="absolute right-2.5 top-1/2 -translate-y-1/2 text-slate-400">
                  <X className="w-3.5 h-3.5" />
                </button>
              )}
            </div>

            <div className="grid grid-cols-3 gap-2">
              <select
                value={dailyTypeFilter}
                onChange={(e) => setDailyTypeFilter(e.target.value as LeaveTypeKey | 'ALL')}
                className="px-2.5 py-1.5 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-[11px] font-semibold"
              >
                <option value="ALL">All Types</option>
                {LEAVE_TYPES.map((t) => (
                  <option key={t.key} value={t.key}>{t.shortCode} — {t.label}</option>
                ))}
              </select>

              <select
                value={dailyStatusFilter}
                onChange={(e) => setDailyStatusFilter(e.target.value as LeaveStatus | 'ALL')}
                className="px-2.5 py-1.5 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-[11px] font-semibold"
              >
                <option value="ALL">All Statuses</option>
                <option value="APPROVED">Approved</option>
                <option value="PENDING">Pending</option>
                <option value="REJECTED">Rejected</option>
                <option value="CANCELLED">Cancelled</option>
              </select>

              <div className="relative">
                <input
                  type="date"
                  value={dailyDateFilter}
                  onChange={(e) => setDailyDateFilter(e.target.value)}
                  className="w-full px-2 py-1.5 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-[11px] font-semibold"
                  title="Filter by active leave date"
                />
              </div>
            </div>

            {dailyDateFilter && (
              <div className="flex items-center justify-between text-[11px] text-violet-700 dark:text-violet-300 bg-violet-50 dark:bg-violet-950/40 px-2.5 py-1 rounded-lg">
                <span>Showing leaves covering: <strong>{dailyDateFilter}</strong></span>
                <button onClick={() => setDailyDateFilter('')} className="font-bold underline">Clear date</button>
              </div>
            )}
          </div>

          {/* Feed */}
          {filteredDailyLeaves.length === 0 ? (
            <div className="rounded-2xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 p-8 text-center">
              <CalendarCheck2 className="w-10 h-10 text-violet-400 mx-auto mb-2" />
              <p className="text-sm font-bold text-slate-800 dark:text-slate-100">No leave applications match</p>
              <p className="text-xs text-slate-500 mt-1">Tap "Record Leave" to log a new daily leave application.</p>
            </div>
          ) : (
            <div className="space-y-2.5">
              {filteredDailyLeaves.map((rec) => {
                const meta = getLeaveMeta(rec.leaveType, rec.customTypeLabel);
                const statusBadge =
                  rec.status === 'APPROVED'
                    ? 'bg-emerald-100 text-emerald-800 dark:bg-emerald-950 dark:text-emerald-300'
                    : rec.status === 'PENDING'
                    ? 'bg-amber-100 text-amber-800 dark:bg-amber-950 dark:text-amber-300'
                    : 'bg-rose-100 text-rose-800 dark:bg-rose-950 dark:text-rose-300';

                return (
                  <div
                    key={rec.id}
                    className="rounded-2xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 p-3.5 shadow-xs space-y-2.5"
                  >
                    <div className="flex items-start justify-between gap-2">
                      <div className="min-w-0">
                        <div className="flex items-center gap-1.5 flex-wrap">
                          <span className={`px-2 py-0.5 rounded-md text-[10px] font-extrabold ${meta.badgeClass}`}>
                            {meta.shortCode} • {meta.displayLabel}
                          </span>
                          <span className={`px-2 py-0.5 rounded-md text-[10px] font-extrabold ${statusBadge}`}>
                            {rec.status}
                          </span>
                        </div>
                        <button
                          onClick={() => {
                            setSelectedEmployeeId(rec.employeeId);
                            const [yr, mo] = rec.fromDate.split('-').map(Number);
                            if (yr && mo) { setSelectedYear(yr); setSelectedMonth(mo); }
                            setActiveTab('EMPLOYEE_MONTH');
                          }}
                          className="text-left mt-1.5 group"
                        >
                          <div className="text-sm font-extrabold text-slate-900 dark:text-white group-hover:text-violet-600 transition">
                            {rec.employeeName}
                          </div>
                          <div className="text-[11px] font-medium text-slate-500 dark:text-slate-400">
                            {rec.designation} • {rec.department}
                          </div>
                        </button>
                      </div>

                      <div className="text-right shrink-0">
                        <div className="text-base font-black text-violet-700 dark:text-violet-300 tabular-nums">
                          {formatDaysNum(rec.days)} {rec.days === 1 ? 'Day' : 'Days'}
                        </div>
                        <div className="text-[10.5px] font-semibold text-slate-500 tabular-nums">
                          {rec.fromDate === rec.toDate ? rec.fromDate : `${rec.fromDate} → ${rec.toDate}`}
                        </div>
                      </div>
                    </div>

                    <div className="text-xs text-slate-700 dark:text-slate-300 bg-slate-50 dark:bg-slate-800/60 rounded-xl px-3 py-2">
                      <span className="font-semibold">Reason:</span> {rec.reason}
                      {rec.relieverName && (
                        <span className="block text-[11px] text-slate-500 mt-0.5">
                          Covering / Reliever: <strong>{rec.relieverName}</strong> • Approved By: {rec.approvedBy}
                        </span>
                      )}
                    </div>

                    {/* Linked Employee Personal Quota Snapshot */}
                    {(() => {
                      const linkedEmp = store.employees.find((e) => e.id === rec.employeeId);
                      if (!linkedEmp) return null;
                      const recYear = Number(rec.fromDate.slice(0, 4)) || selectedYear;
                      const recMonth = Number(rec.fromDate.slice(5, 7)) || selectedMonth;
                      const overview = computeEmployeeQuotaOverview(linkedEmp, store.leaves, recYear, recMonth);
                      const bucketKey = getQuotaBucketForLeaveType(rec.leaveType);
                      const stat = overview.buckets[bucketKey];
                      const policy = store.org.quotaPolicyMode;
                      const showY = policy === 'YEARLY' || policy === 'BOTH';
                      const showM = policy === 'MONTHLY' || policy === 'BOTH';
                      const recMonthDays = getDaysInMonthForLeave(rec, recYear, recMonth);

                      const projYearRem =
                        stat.remaining !== null
                          ? rec.status === 'PENDING'
                            ? Math.round((stat.remaining - rec.days) * 10) / 10
                            : stat.remaining
                          : null;
                      const projMonthRem =
                        stat.monthlyRemaining !== null
                          ? rec.status === 'PENDING'
                            ? Math.round((stat.monthlyRemaining - recMonthDays) * 10) / 10
                            : stat.monthlyRemaining
                          : null;
                      const isOver =
                        (showY && projYearRem !== null && projYearRem < 0) ||
                        (showM && projMonthRem !== null && projMonthRem < 0);

                      return (
                        <div
                          className={`rounded-xl px-3 py-1.5 border flex items-center justify-between gap-2 text-[11px] ${
                            isOver
                              ? 'bg-rose-50 dark:bg-rose-950/40 border-rose-200 dark:border-rose-800/60 text-rose-800 dark:text-rose-200'
                              : 'bg-violet-50/70 dark:bg-violet-950/30 border-violet-200/70 dark:border-violet-800/40 text-violet-900 dark:text-violet-200'
                          }`}
                        >
                          <div className="flex items-center gap-1.5 min-w-0">
                            {isOver ? (
                              <AlertTriangle className="w-3.5 h-3.5 text-rose-600 shrink-0" />
                            ) : (
                              <Link2 className="w-3.5 h-3.5 text-violet-600 shrink-0" />
                            )}
                            <span className="truncate font-semibold">
                              {stat.quota !== null ? (
                                <>
                                  {stat.label}:{' '}
                                  {showM && (
                                    <span>
                                      {MONTH_NAMES[recMonth - 1].slice(0, 3)}{' '}
                                      <strong>{formatDaysNum(stat.monthlyApproved)}/{stat.monthlyQuota}d</strong>
                                      {projMonthRem !== null && projMonthRem < 0
                                        ? ` (Over ${formatDaysNum(Math.abs(projMonthRem))}d)`
                                        : ` (${formatDaysNum(projMonthRem ?? 0)}d left)`}
                                    </span>
                                  )}
                                  {showM && showY && ' • '}
                                  {showY && (
                                    <span>
                                      {recYear}{' '}
                                      <strong>{formatDaysNum(stat.approved)}/{stat.quota}d</strong>
                                      {projYearRem !== null && projYearRem < 0
                                        ? ` (Over ${formatDaysNum(Math.abs(projYearRem))}d)`
                                        : ` (${formatDaysNum(projYearRem ?? 0)}d left)`}
                                    </span>
                                  )}
                                </>
                              ) : (
                                <>Unpaid Leave ({recYear}): {formatDaysNum(stat.approved)}d logged</>
                              )}
                            </span>
                          </div>
                          <button
                            onClick={() => {
                              setExpandedEmpId(linkedEmp.id);
                              setActiveTab('STAFF_ORG');
                            }}
                            className="text-[10.5px] font-extrabold underline shrink-0"
                          >
                            Quotas →
                          </button>
                        </div>
                      );
                    })()}

                    {/* Row Actions */}
                    <div className="flex items-center justify-between gap-2 pt-0.5 flex-wrap">
                      <div className="flex items-center gap-1">
                        {rec.status !== 'APPROVED' && (
                          <button
                            onClick={() => {
                              setStore({
                                ...store,
                                leaves: store.leaves.map((l) => (l.id === rec.id ? { ...l, status: 'APPROVED' } : l)),
                              });
                              showToast('Leave marked Approved');
                            }}
                            className="px-2 py-1 rounded-lg bg-emerald-50 hover:bg-emerald-100 dark:bg-emerald-950/60 text-emerald-700 dark:text-emerald-300 text-[10.5px] font-bold flex items-center gap-1"
                          >
                            <CheckCircle2 className="w-3 h-3" /> Approve
                          </button>
                        )}
                        {rec.status !== 'REJECTED' && (
                          <button
                            onClick={() => {
                              setStore({
                                ...store,
                                leaves: store.leaves.map((l) => (l.id === rec.id ? { ...l, status: 'REJECTED' } : l)),
                              });
                              showToast('Leave marked Rejected');
                            }}
                            className="px-2 py-1 rounded-lg bg-rose-50 hover:bg-rose-100 dark:bg-rose-950/60 text-rose-700 dark:text-rose-300 text-[10.5px] font-bold flex items-center gap-1"
                          >
                            <XCircle className="w-3 h-3" /> Reject
                          </button>
                        )}
                      </div>

                      <div className="flex items-center gap-1.5">
                        <button
                          onClick={() => {
                            const slip = buildSingleSlipPdf(rec);
                            triggerBlobDownload(slip.blob, slip.fileName);
                            showToast(`Downloaded ${slip.fileName}`);
                          }}
                          className="px-2.5 py-1 rounded-lg bg-slate-100 hover:bg-slate-200 dark:bg-slate-800 text-slate-700 dark:text-slate-200 text-[10.5px] font-bold flex items-center gap-1"
                          title={`Download ${rec.status} Leave Slip PDF (with full quota details)`}
                        >
                          <Download className="w-3 h-3" /> Slip PDF
                        </button>
                        <button
                          onClick={() => {
                            const slip = buildSingleSlipPdf(rec);
                            const empPhone = store.employees.find((e) => e.id === rec.employeeId)?.phone || '';
                            openShareFlow(`Share ${rec.status} Leave Slip — ${rec.employeeName}`, slip, empPhone);
                          }}
                          className="px-2.5 py-1 rounded-lg bg-emerald-600 hover:bg-emerald-700 text-white text-[10.5px] font-bold flex items-center gap-1"
                          title={`Share ${rec.status} Slip & Quota Details on WhatsApp`}
                        >
                          <Share2 className="w-3 h-3" /> WhatsApp
                        </button>
                        <button
                          onClick={() => openEditLeaveModal(rec)}
                          className="p-1.5 rounded-lg text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800"
                          title="Edit"
                        >
                          <Edit3 className="w-3.5 h-3.5" />
                        </button>
                        <button
                          onClick={() => {
                            setStore({ ...store, leaves: store.leaves.filter((l) => l.id !== rec.id) });
                            showToast('Leave record deleted');
                          }}
                          className="p-1.5 rounded-lg text-rose-500 hover:bg-rose-50 dark:hover:bg-rose-950/50"
                          title="Delete"
                        >
                          <Trash2 className="w-3.5 h-3.5" />
                        </button>
                      </div>
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </div>
      )}

      {/* =====================================================================
          TAB 2: VISUAL MONTHLY LEAVE CALENDAR & AVAILABILITY PATTERNS
         ===================================================================== */}
      {activeTab === 'CALENDAR' && (() => {
        const monthPrefix = `${selectedYear}-${String(selectedMonth).padStart(2, '0')}`;
        const daysInMonth = new Date(selectedYear, selectedMonth, 0).getDate();
        const firstDow = new Date(selectedYear, selectedMonth - 1, 1).getDay(); // 0=Sun..6=Sat
        const totalCells = Math.ceil((firstDow + daysInMonth) / 7) * 7;
        const deptOptions = Array.from(new Set(store.employees.map((e) => e.department).filter(Boolean)));

        const scopedEmployees = store.employees.filter((emp) => {
          if (calEmpFilter !== 'ALL' && emp.id !== calEmpFilter) return false;
          if (calDeptFilter !== 'ALL' && emp.department !== calDeptFilter) return false;
          return true;
        });
        const scopedEmpIds = new Set(scopedEmployees.map((e) => e.id));

        const scopedLeaves = store.leaves.filter((l) => {
          if (calEmpFilter !== 'ALL' && l.employeeId !== calEmpFilter) return false;
          if (calEmpFilter === 'ALL' && calDeptFilter !== 'ALL' && !scopedEmpIds.has(l.employeeId) && l.department !== calDeptFilter) return false;
          if (calStatusFilter === 'APPROVED') return l.status === 'APPROVED';
          if (calStatusFilter === 'ACTIVE') return l.status === 'APPROVED' || l.status === 'PENDING';
          return true;
        });

        const isOffDay = (dow: number) =>
          store.org.weekendRule === 'SUNDAY_ONLY'
            ? dow === 0
            : store.org.weekendRule === 'SAT_SUN'
            ? dow === 0 || dow === 6
            : false;

        // Build map of ISO date -> leaves active on that date
        const dayMap: Record<string, LeaveRecord[]> = {};
        let peakCount = 0;
        let peakDate = '';
        let zeroLeaveWorkdays = 0;
        const uniqueStaffOffMonth = new Set<string>();

        for (let d = 1; d <= daysInMonth; d++) {
          const iso = `${monthPrefix}-${String(d).padStart(2, '0')}`;
          const dow = (firstDow + d - 1) % 7;
          const matches = scopedLeaves.filter((l) => l.fromDate <= iso && l.toDate >= iso);
          dayMap[iso] = matches;
          if (matches.length > peakCount) {
            peakCount = matches.length;
            peakDate = iso;
          }
          if (matches.length === 0 && !isOffDay(dow)) {
            zeroLeaveWorkdays++;
          }
          matches.forEach((m) => uniqueStaffOffMonth.add(m.employeeId));
        }

        // Resolve active selected date inside current viewed month
        const effectiveSelectedDate =
          selectedCalendarDate.startsWith(monthPrefix) &&
          Number(selectedCalendarDate.slice(8, 10)) >= 1 &&
          Number(selectedCalendarDate.slice(8, 10)) <= daysInMonth
            ? selectedCalendarDate
            : today.startsWith(monthPrefix)
            ? today
            : peakDate || `${monthPrefix}-01`;

        const selectedDayLeaves = dayMap[effectiveSelectedDate] || [];
        const onLeaveIdsOnSelected = new Set(selectedDayLeaves.map((l) => l.employeeId));
        const availableStaffOnSelected = scopedEmployees.filter((e) => !onLeaveIdsOnSelected.has(e.id));
        const selectedDateObj = new Date(`${effectiveSelectedDate}T00:00:00`);
        const selectedWeekdayLabel = isNaN(selectedDateObj.getTime())
          ? ''
          : ['Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday'][selectedDateObj.getDay()];

        return (
          <div className="space-y-3">
            {/* Calendar Controls Card */}
            <div className="rounded-2xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 p-3.5 space-y-3">
              {/* Month & Year Navigator */}
              <div className="flex items-center justify-between gap-2 bg-violet-50 dark:bg-violet-950/40 rounded-xl p-1.5 border border-violet-200/70 dark:border-violet-800/40">
                <button
                  onClick={() => shiftMonth(-1)}
                  className="p-2 rounded-lg hover:bg-white dark:hover:bg-slate-800 text-violet-700 dark:text-violet-300"
                  title="Previous Month"
                >
                  <ChevronLeft className="w-4 h-4" />
                </button>
                <div className="flex items-center gap-2">
                  <select
                    value={selectedMonth}
                    onChange={(e) => setSelectedMonth(Number(e.target.value))}
                    className="bg-transparent text-xs font-extrabold text-violet-900 dark:text-violet-200 outline-hidden"
                  >
                    {MONTH_NAMES.map((mName, idx) => (
                      <option key={mName} value={idx + 1} className="text-slate-900">{mName}</option>
                    ))}
                  </select>
                  <select
                    value={selectedYear}
                    onChange={(e) => setSelectedYear(Number(e.target.value))}
                    className="bg-transparent text-xs font-extrabold text-violet-900 dark:text-violet-200 outline-hidden"
                  >
                    {Array.from({ length: 8 }, (_, k) => now.getFullYear() - 4 + k).map((y) => (
                      <option key={y} value={y} className="text-slate-900">{y}</option>
                    ))}
                  </select>
                  <button
                    onClick={() => {
                      setSelectedYear(now.getFullYear());
                      setSelectedMonth(now.getMonth() + 1);
                      setSelectedCalendarDate(today);
                    }}
                    className="px-2 py-0.5 rounded-md bg-white dark:bg-slate-800 text-[10px] font-extrabold text-violet-700 dark:text-violet-300 border border-violet-200 dark:border-violet-700"
                  >
                    Today
                  </button>
                </div>
                <button
                  onClick={() => shiftMonth(1)}
                  className="p-2 rounded-lg hover:bg-white dark:hover:bg-slate-800 text-violet-700 dark:text-violet-300"
                  title="Next Month"
                >
                  <ChevronRight className="w-4 h-4" />
                </button>
              </div>

              {/* Staff / Department / Status Filters */}
              <div className="grid grid-cols-1 sm:grid-cols-3 gap-2">
                <select
                  value={calEmpFilter}
                  onChange={(e) => setCalEmpFilter(e.target.value)}
                  className="px-2.5 py-1.5 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-[11px] font-bold"
                >
                  <option value="ALL">All Staff ({store.employees.length})</option>
                  {store.employees.map((emp) => (
                    <option key={emp.id} value={emp.id}>
                      {emp.name} — {emp.designation}
                    </option>
                  ))}
                </select>

                <select
                  value={calDeptFilter}
                  onChange={(e) => setCalDeptFilter(e.target.value)}
                  disabled={calEmpFilter !== 'ALL'}
                  className="px-2.5 py-1.5 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-[11px] font-semibold disabled:opacity-50"
                >
                  <option value="ALL">All Departments</option>
                  {deptOptions.map((d) => (
                    <option key={d} value={d}>{d}</option>
                  ))}
                </select>

                <select
                  value={calStatusFilter}
                  onChange={(e) => setCalStatusFilter(e.target.value as 'ACTIVE' | 'APPROVED' | 'ALL')}
                  className="px-2.5 py-1.5 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-[11px] font-semibold"
                >
                  <option value="ACTIVE">Approved + Pending</option>
                  <option value="APPROVED">Approved Only</option>
                  <option value="ALL">All Statuses</option>
                </select>
              </div>

              {/* Availability Pattern Insights Strip */}
              <div className="grid grid-cols-3 gap-2">
                <div className="rounded-xl bg-slate-50 dark:bg-slate-800/70 px-2.5 py-2 border border-slate-200/70 dark:border-slate-700/60">
                  <div className="text-[9.5px] font-bold text-slate-500 uppercase">Staff w/ Leave</div>
                  <div className="text-xs font-black text-slate-900 dark:text-white mt-0.5">
                    {uniqueStaffOffMonth.size} / {scopedEmployees.length} staff
                  </div>
                </div>
                <button
                  type="button"
                  onClick={() => { if (peakDate) setSelectedCalendarDate(peakDate); }}
                  disabled={!peakDate}
                  className="text-left rounded-xl bg-rose-50/70 dark:bg-rose-950/30 px-2.5 py-2 border border-rose-200/70 dark:border-rose-800/40 disabled:opacity-60"
                >
                  <div className="text-[9.5px] font-bold text-rose-700 dark:text-rose-300 uppercase">Peak Absence</div>
                  <div className="text-xs font-black text-rose-900 dark:text-rose-200 mt-0.5 truncate">
                    {peakCount > 0 ? `${peakCount} off (${peakDate.slice(8)} ${MONTH_NAMES[selectedMonth - 1].slice(0, 3)})` : '0 leaves'}
                  </div>
                </button>
                <div className="rounded-xl bg-emerald-50/70 dark:bg-emerald-950/30 px-2.5 py-2 border border-emerald-200/70 dark:border-emerald-800/40">
                  <div className="text-[9.5px] font-bold text-emerald-700 dark:text-emerald-300 uppercase">100% Full Days</div>
                  <div className="text-xs font-black text-emerald-900 dark:text-emerald-200 mt-0.5">
                    {zeroLeaveWorkdays} workdays
                  </div>
                </div>
              </div>
            </div>

            {/* Interactive 7-Column Monthly Calendar Grid */}
            <div className="rounded-2xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 p-2.5 sm:p-3.5 space-y-2">
              <div className="grid grid-cols-7 gap-1 text-center">
                {['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'].map((wd, idx) => (
                  <div
                    key={wd}
                    className={`py-1 text-[10px] font-extrabold uppercase tracking-wider ${
                      isOffDay(idx) ? 'text-rose-500 dark:text-rose-400' : 'text-slate-500 dark:text-slate-400'
                    }`}
                  >
                    {wd}
                  </div>
                ))}
              </div>

              <div className="grid grid-cols-7 gap-1 sm:gap-1.5">
                {Array.from({ length: totalCells }, (_, idx) => {
                  const dayNum = idx - firstDow + 1;
                  if (dayNum < 1 || dayNum > daysInMonth) {
                    return (
                      <div
                        key={`empty_${idx}`}
                        className="min-h-[64px] sm:min-h-[82px] rounded-xl bg-slate-50/50 dark:bg-slate-950/30 border border-transparent"
                      />
                    );
                  }

                  const iso = `${monthPrefix}-${String(dayNum).padStart(2, '0')}`;
                  const dow = idx % 7;
                  const offDay = isOffDay(dow);
                  const dayLeaves = dayMap[iso] || [];
                  const leaveCount = dayLeaves.length;
                  const isTodayCell = iso === today;
                  const isSelectedCell = iso === effectiveSelectedDate;
                  const hasOverlap = leaveCount >= 2;

                  let cellTone = offDay
                    ? 'bg-slate-100/75 dark:bg-slate-800/45 border-slate-200/70 dark:border-slate-800'
                    : 'bg-white dark:bg-slate-900 border-slate-200/90 dark:border-slate-800';
                  if (hasOverlap) {
                    cellTone = 'bg-rose-50/90 dark:bg-rose-950/35 border-rose-300 dark:border-rose-800/70';
                  } else if (leaveCount === 1) {
                    cellTone = 'bg-violet-50/85 dark:bg-violet-950/30 border-violet-200 dark:border-violet-800/60';
                  }

                  return (
                    <button
                      key={iso}
                      type="button"
                      onClick={() => setSelectedCalendarDate(iso)}
                      className={`min-h-[64px] sm:min-h-[82px] rounded-xl p-1 sm:p-1.5 border text-left flex flex-col justify-between transition relative ${cellTone} ${
                        isSelectedCell
                          ? 'ring-2 ring-violet-600 dark:ring-violet-400 shadow-sm z-10'
                          : 'hover:border-violet-400 dark:hover:border-violet-600'
                      }`}
                    >
                      {/* Top row: Day number & count badge */}
                      <div className="flex items-center justify-between gap-0.5 w-full">
                        <span
                          className={`text-[11px] sm:text-xs font-extrabold leading-none tabular-nums px-1 py-0.5 rounded-md ${
                            isTodayCell
                              ? 'bg-violet-600 text-white'
                              : offDay
                              ? 'text-rose-600 dark:text-rose-400'
                              : 'text-slate-800 dark:text-slate-100'
                          }`}
                        >
                          {dayNum}
                        </span>
                        {leaveCount > 0 && (
                          <span
                            className={`px-1 py-0.5 rounded text-[8.5px] sm:text-[9px] font-black leading-none tabular-nums ${
                              hasOverlap
                                ? 'bg-rose-600 text-white'
                                : 'bg-violet-600 text-white'
                            }`}
                          >
                            {leaveCount}
                          </span>
                        )}
                      </div>

                      {/* Leave Entries Pills */}
                      <div className="space-y-0.5 w-full mt-1 overflow-hidden">
                        {dayLeaves.slice(0, 2).map((rec) => {
                          const meta = getLeaveMeta(rec.leaveType, rec.customTypeLabel);
                          const shortName = rec.employeeName.replace(/^Dr\.\s+/i, '').split(' ')[0];
                          const isPending = rec.status === 'PENDING';
                          return (
                            <div
                              key={rec.id}
                              className={`px-1 py-0.5 rounded text-[8.5px] sm:text-[9.5px] font-bold truncate leading-tight ${meta.badgeClass} ${
                                isPending ? 'border border-dashed border-amber-500' : ''
                              }`}
                              title={`${rec.employeeName} — ${meta.displayLabel} (${rec.status})`}
                            >
                              <span className="hidden sm:inline">{shortName} • </span>
                              {meta.shortCode}
                            </div>
                          );
                        })}
                        {leaveCount > 2 && (
                          <div className="text-[8.5px] font-extrabold text-rose-700 dark:text-rose-300 px-0.5 leading-tight">
                            +{leaveCount - 2} more
                          </div>
                        )}
                        {leaveCount === 0 && offDay && (
                          <div className="text-[8px] font-bold text-slate-400 uppercase tracking-tight hidden sm:block">
                            Off
                          </div>
                        )}
                      </div>
                    </button>
                  );
                })}
              </div>

              {/* Legend */}
              <div className="flex flex-wrap items-center justify-between gap-2 pt-2 border-t border-slate-100 dark:border-slate-800 text-[10px]">
                <div className="flex flex-wrap items-center gap-1.5">
                  {LEAVE_TYPES.slice(0, 6).map((lt) => (
                    <span key={lt.key} className={`px-1.5 py-0.5 rounded font-bold ${lt.badgeClass}`}>
                      {lt.shortCode} {lt.key === 'HALF_DAY' ? 'Half' : lt.key === 'SHORT' ? 'Short' : lt.label.split(' ')[0]}
                    </span>
                  ))}
                  <span className="px-1.5 py-0.5 rounded font-bold bg-amber-50 text-amber-800 dark:bg-amber-950/60 dark:text-amber-200 border border-dashed border-amber-500">
                    Pending
                  </span>
                </div>
                <div className="flex items-center gap-2 text-slate-500 font-semibold">
                  <span className="inline-flex items-center gap-1">
                    <span className="w-2.5 h-2.5 rounded bg-violet-200 dark:bg-violet-900 border border-violet-400 inline-block" /> 1 off
                  </span>
                  <span className="inline-flex items-center gap-1">
                    <span className="w-2.5 h-2.5 rounded bg-rose-200 dark:bg-rose-900 border border-rose-400 inline-block" /> 2+ overlap
                  </span>
                </div>
              </div>
            </div>

            {/* Selected Date Staff Leave & Availability Panel */}
            <div className="rounded-2xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 p-4 space-y-3">
              <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-100 dark:border-slate-800 pb-2.5">
                <div>
                  <div className="text-xs font-extrabold text-slate-900 dark:text-white flex items-center gap-1.5">
                    <Calendar className="w-3.5 h-3.5 text-violet-600" />
                    {selectedWeekdayLabel}, {effectiveSelectedDate}
                  </div>
                  <p className="text-[11px] text-slate-500 mt-0.5">
                    <strong>{selectedDayLeaves.length}</strong> on leave •{' '}
                    <strong className="text-emerald-600 dark:text-emerald-400">{availableStaffOnSelected.length}</strong> staff available
                  </p>
                </div>
                <button
                  onClick={() => openNewLeaveModal(calEmpFilter !== 'ALL' ? calEmpFilter : undefined, effectiveSelectedDate)}
                  className="px-3 py-1.5 rounded-xl bg-violet-600 hover:bg-violet-700 text-white text-xs font-bold flex items-center gap-1"
                >
                  <Plus className="w-3.5 h-3.5" /> Record for {effectiveSelectedDate.slice(5)}
                </button>
              </div>

              {/* Staff On Leave This Day */}
              {selectedDayLeaves.length === 0 ? (
                <div className="rounded-xl bg-emerald-50/70 dark:bg-emerald-950/25 border border-emerald-200/70 dark:border-emerald-800/40 p-3 text-center">
                  <p className="text-xs font-bold text-emerald-800 dark:text-emerald-200">
                    100% Staff Available on {effectiveSelectedDate}
                  </p>
                  <p className="text-[11px] text-emerald-700/80 dark:text-emerald-300/80 mt-0.5">
                    No leave applications cover this date for the selected filter.
                  </p>
                </div>
              ) : (
                <div className="space-y-2">
                  <div className="text-[10.5px] font-extrabold uppercase tracking-wide text-slate-500">
                    Employees On Leave ({selectedDayLeaves.length})
                  </div>
                  {selectedDayLeaves.map((rec) => {
                    const meta = getLeaveMeta(rec.leaveType, rec.customTypeLabel);
                    const statusBadge =
                      rec.status === 'APPROVED'
                        ? 'bg-emerald-100 text-emerald-800 dark:bg-emerald-950 dark:text-emerald-300'
                        : rec.status === 'PENDING'
                        ? 'bg-amber-100 text-amber-800 dark:bg-amber-950 dark:text-amber-300'
                        : 'bg-rose-100 text-rose-800 dark:bg-rose-950 dark:text-rose-300';
                    return (
                      <div
                        key={rec.id}
                        className="rounded-xl border border-slate-200 dark:border-slate-800 bg-slate-50/60 dark:bg-slate-800/40 p-2.5 flex items-start justify-between gap-2"
                      >
                        <div className="min-w-0">
                          <div className="flex items-center gap-1.5 flex-wrap">
                            <span className={`px-1.5 py-0.5 rounded text-[9.5px] font-extrabold ${meta.badgeClass}`}>
                              {meta.shortCode} • {meta.displayLabel}
                            </span>
                            <span className={`px-1.5 py-0.5 rounded text-[9.5px] font-extrabold ${statusBadge}`}>
                              {rec.status}
                            </span>
                            <span className="text-[10px] font-bold text-slate-500">
                              {rec.fromDate === rec.toDate ? rec.fromDate : `${rec.fromDate} → ${rec.toDate}`} ({formatDaysNum(rec.days)}d)
                            </span>
                          </div>
                          <button
                            onClick={() => {
                              setSelectedEmployeeId(rec.employeeId);
                              setActiveTab('EMPLOYEE_MONTH');
                            }}
                            className="text-left mt-1 hover:text-violet-600 transition"
                          >
                            <div className="text-xs font-extrabold text-slate-900 dark:text-white">{rec.employeeName}</div>
                            <div className="text-[10.5px] text-slate-500">
                              {rec.designation} • {rec.department}
                              {rec.relieverName ? ` • Reliever: ${rec.relieverName}` : ''}
                            </div>
                          </button>
                          <div className="text-[11px] text-slate-600 dark:text-slate-300 mt-0.5">{rec.reason}</div>
                        </div>
                        <div className="flex items-center gap-1 shrink-0">
                          <button
                            onClick={() => {
                              const slip = buildSingleSlipPdf(rec);
                              triggerBlobDownload(slip.blob, slip.fileName);
                              showToast(`Downloaded ${slip.fileName}`);
                            }}
                            className="p-1.5 rounded-lg text-slate-600 dark:text-slate-300 hover:bg-white dark:hover:bg-slate-800"
                            title={`Download ${rec.status} Slip PDF`}
                          >
                            <Download className="w-3.5 h-3.5" />
                          </button>
                          <button
                            onClick={() => {
                              const slip = buildSingleSlipPdf(rec);
                              const empPhone = store.employees.find((e) => e.id === rec.employeeId)?.phone || '';
                              openShareFlow(`Share ${rec.status} Leave Slip — ${rec.employeeName}`, slip, empPhone);
                            }}
                            className="p-1.5 rounded-lg text-emerald-600 dark:text-emerald-400 hover:bg-emerald-50 dark:hover:bg-emerald-950/50"
                            title={`Share ${rec.status} Slip on WhatsApp`}
                          >
                            <Share2 className="w-3.5 h-3.5" />
                          </button>
                          <button
                            onClick={() => openEditLeaveModal(rec)}
                            className="p-1.5 rounded-lg text-slate-500 hover:bg-white dark:hover:bg-slate-800"
                            title="Edit leave"
                          >
                            <Edit3 className="w-3.5 h-3.5" />
                          </button>
                        </div>
                      </div>
                    );
                  })}
                </div>
              )}

              {/* Available / Present Staff Chips */}
              {availableStaffOnSelected.length > 0 && (
                <div className="space-y-1.5 pt-1">
                  <div className="text-[10.5px] font-extrabold uppercase tracking-wide text-emerald-700 dark:text-emerald-400">
                    Available / On-Duty Staff ({availableStaffOnSelected.length})
                  </div>
                  <div className="flex flex-wrap gap-1.5">
                    {availableStaffOnSelected.map((emp) => (
                      <button
                        key={emp.id}
                        type="button"
                        onClick={() => {
                          setSelectedEmployeeId(emp.id);
                          setActiveTab('EMPLOYEE_MONTH');
                        }}
                        className="px-2 py-1 rounded-lg bg-emerald-50 dark:bg-emerald-950/40 border border-emerald-200/80 dark:border-emerald-800/50 text-[10.5px] font-bold text-emerald-900 dark:text-emerald-200 hover:bg-emerald-100 transition"
                      >
                        {emp.name} <span className="font-normal opacity-75">({emp.designation})</span>
                      </button>
                    ))}
                  </div>
                </div>
              )}
            </div>
          </div>
        );
      })()}

      {/* =====================================================================
          TAB 3: EMPLOYEE MONTHLY LEAVE RECORD (ANY EMPLOYEE, ANY MONTH)
         ===================================================================== */}
      {activeTab === 'EMPLOYEE_MONTH' && (
        <div className="space-y-3">
          {/* Employee & Month Selector Card */}
          <div className="rounded-2xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 p-3.5 space-y-3">
            <div>
              <label className="text-[11px] font-bold text-slate-500 uppercase block mb-1">Select Employee</label>
              <select
                value={selectedEmployeeId}
                onChange={(e) => setSelectedEmployeeId(e.target.value)}
                className="w-full px-3 py-2.5 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs font-bold text-slate-900 dark:text-white"
              >
                {store.employees.length === 0 ? (
                  <option value="">No employees yet — add staff first</option>
                ) : (
                  store.employees.map((e) => (
                    <option key={e.id} value={e.id}>
                      {e.name} — {e.designation} ({e.department})
                    </option>
                  ))
                )}
              </select>
            </div>

            {/* Month Navigator */}
            <div className="flex items-center justify-between gap-2 bg-violet-50 dark:bg-violet-950/40 rounded-xl p-1.5 border border-violet-200/70 dark:border-violet-800/40">
              <button
                onClick={() => shiftMonth(-1)}
                className="p-2 rounded-lg hover:bg-white dark:hover:bg-slate-800 text-violet-700 dark:text-violet-300"
              >
                <ChevronLeft className="w-4 h-4" />
              </button>
              <div className="flex items-center gap-2">
                <select
                  value={selectedMonth}
                  onChange={(e) => setSelectedMonth(Number(e.target.value))}
                  className="bg-transparent text-xs font-extrabold text-violet-900 dark:text-violet-200 outline-hidden"
                >
                  {MONTH_NAMES.map((mName, idx) => (
                    <option key={mName} value={idx + 1} className="text-slate-900">{mName}</option>
                  ))}
                </select>
                <select
                  value={selectedYear}
                  onChange={(e) => setSelectedYear(Number(e.target.value))}
                  className="bg-transparent text-xs font-extrabold text-violet-900 dark:text-violet-200 outline-hidden"
                >
                  {Array.from({ length: 8 }, (_, k) => now.getFullYear() - 4 + k).map((y) => (
                    <option key={y} value={y} className="text-slate-900">{y}</option>
                  ))}
                </select>
              </div>
              <button
                onClick={() => shiftMonth(1)}
                className="p-2 rounded-lg hover:bg-white dark:hover:bg-slate-800 text-violet-700 dark:text-violet-300"
              >
                <ChevronRight className="w-4 h-4" />
              </button>
            </div>
          </div>

          {selectedEmployee ? (
            <>
              {/* Employee Summary + Export Actions */}
              <div className="rounded-2xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 p-4 space-y-3">
                <div className="flex items-start justify-between gap-2">
                  <div>
                    <div className="text-base font-black text-slate-900 dark:text-white">{selectedEmployee.name}</div>
                    <div className="text-xs text-slate-500 font-semibold">
                      {selectedEmployee.designation} • {selectedEmployee.department} • {selectedEmployee.empCode}
                    </div>
                  </div>
                  <div className="text-right">
                    <div className="text-xl font-black text-violet-700 dark:text-violet-300 tabular-nums">
                      {formatDaysNum(employeeMonthSummary.approvedDays)}d
                    </div>
                    <div className="text-[10px] font-bold text-slate-500 uppercase">
                      {MONTH_NAMES[selectedMonth - 1]} Total
                    </div>
                  </div>
                </div>

                {/* Type Breakdown Pills */}
                {(() => {
                  const policy = store.org.quotaPolicyMode;
                  const showY = policy === 'YEARLY' || policy === 'BOTH';
                  const showM = policy === 'MONTHLY' || policy === 'BOTH';
                  const mShort = MONTH_NAMES[selectedMonth - 1].slice(0, 3);
                  const otherMonthTotal =
                    employeeMonthSummary.byType.HALF_DAY +
                    employeeMonthSummary.byType.SHORT +
                    employeeMonthSummary.byType.PARENTAL +
                    employeeMonthSummary.byType.CUSTOM;

                  return (
                    <div className="grid grid-cols-3 gap-2">
                      <div className="rounded-xl bg-indigo-50 dark:bg-indigo-950/40 p-2.5">
                        <div className="text-[10px] font-bold text-indigo-700 dark:text-indigo-300">CASUAL (CL)</div>
                        <div className="text-sm font-black text-slate-900 dark:text-white">
                          {formatDaysNum(employeeMonthSummary.byType.CASUAL)}d
                        </div>
                        {showM && (
                          <div className="text-[10px] text-indigo-700/80 dark:text-indigo-300/80 font-semibold">
                            {mShort} {formatDaysNum(employeeMonthSummary.byType.CASUAL)} / {selectedEmployee.monthlyCasualQuota} mo
                          </div>
                        )}
                        {showY && (
                          <div className="text-[10px] text-slate-500">
                            YTD {formatDaysNum(employeeMonthSummary.ytd.CASUAL)} / {selectedEmployee.casualQuota} yr
                          </div>
                        )}
                      </div>
                      <div className="rounded-xl bg-rose-50 dark:bg-rose-950/40 p-2.5">
                        <div className="text-[10px] font-bold text-rose-700 dark:text-rose-300">SICK (SL)</div>
                        <div className="text-sm font-black text-slate-900 dark:text-white">
                          {formatDaysNum(employeeMonthSummary.byType.SICK)}d
                        </div>
                        {showM && (
                          <div className="text-[10px] text-rose-700/80 dark:text-rose-300/80 font-semibold">
                            {mShort} {formatDaysNum(employeeMonthSummary.byType.SICK)} / {selectedEmployee.monthlySickQuota} mo
                          </div>
                        )}
                        {showY && (
                          <div className="text-[10px] text-slate-500">
                            YTD {formatDaysNum(employeeMonthSummary.ytd.SICK)} / {selectedEmployee.sickQuota} yr
                          </div>
                        )}
                      </div>
                      <div className="rounded-xl bg-emerald-50 dark:bg-emerald-950/40 p-2.5">
                        <div className="text-[10px] font-bold text-emerald-700 dark:text-emerald-300">EARNED (EL)</div>
                        <div className="text-sm font-black text-slate-900 dark:text-white">
                          {formatDaysNum(employeeMonthSummary.byType.EARNED)}d
                        </div>
                        {showM && (
                          <div className="text-[10px] text-emerald-700/80 dark:text-emerald-300/80 font-semibold">
                            {mShort} {formatDaysNum(employeeMonthSummary.byType.EARNED)} / {selectedEmployee.monthlyEarnedQuota} mo
                          </div>
                        )}
                        {showY && (
                          <div className="text-[10px] text-slate-500">
                            YTD {formatDaysNum(employeeMonthSummary.ytd.EARNED)} / {selectedEmployee.earnedQuota} yr
                          </div>
                        )}
                      </div>
                      <div className="rounded-xl bg-sky-50 dark:bg-sky-950/40 p-2">
                        <div className="text-[10px] font-bold text-sky-700 dark:text-sky-300">DUTY (OD)</div>
                        <div className="text-xs font-black text-slate-900 dark:text-white">
                          {formatDaysNum(employeeMonthSummary.byType.DUTY)}d
                        </div>
                        {showM && (
                          <div className="text-[10px] text-sky-700/80 dark:text-sky-300/80 font-semibold">
                            {mShort} {formatDaysNum(employeeMonthSummary.byType.DUTY)} / {selectedEmployee.monthlyDutyQuota} mo
                          </div>
                        )}
                        {showY && (
                          <div className="text-[10px] text-slate-500">
                            YTD {formatDaysNum(employeeMonthSummary.ytd.DUTY)} / {selectedEmployee.dutyQuota} yr
                          </div>
                        )}
                      </div>
                      <div className="rounded-xl bg-amber-50 dark:bg-amber-950/40 p-2">
                        <div className="text-[10px] font-bold text-amber-700 dark:text-amber-300">HALF / SHORT</div>
                        <div className="text-xs font-black text-slate-900 dark:text-white">
                          {formatDaysNum(employeeMonthSummary.byType.HALF_DAY + employeeMonthSummary.byType.SHORT)}d
                        </div>
                        {showM && (
                          <div className="text-[10px] text-amber-700/80 dark:text-amber-300/80 font-semibold">
                            Other {formatDaysNum(otherMonthTotal)} / {selectedEmployee.monthlyOtherQuota} mo
                          </div>
                        )}
                        {showY && (
                          <div className="text-[10px] text-slate-500">
                            YTD {formatDaysNum(employeeMonthSummary.ytd.OTHER)} / {selectedEmployee.otherQuota} yr
                          </div>
                        )}
                      </div>
                      <div className="rounded-xl bg-slate-100 dark:bg-slate-800 p-2">
                        <div className="text-[10px] font-bold text-slate-600 dark:text-slate-300">LWP / OTHER</div>
                        <div className="text-xs font-black text-slate-900 dark:text-white">
                          {formatDaysNum(
                            employeeMonthSummary.byType.UNPAID +
                            employeeMonthSummary.byType.PARENTAL +
                            employeeMonthSummary.byType.CUSTOM
                          )}d
                        </div>
                        <div className="text-[10px] text-slate-500">
                          {employeeMonthSummary.byType.UNPAID > 0 ? 'Incl. Unpaid' : 'Special / Custom'}
                        </div>
                      </div>
                    </div>
                  );
                })()}

                {/* Download PDF & Share on WhatsApp Buttons */}
                <div className="grid grid-cols-2 gap-2 pt-1">
                  <button
                    onClick={() => {
                      const pdf = buildEmployeeMonthlyPdf(selectedEmployee);
                      triggerBlobDownload(pdf.blob, pdf.fileName);
                      showToast(`Downloaded ${pdf.fileName}`);
                    }}
                    className="py-2.5 px-3 rounded-xl bg-violet-600 hover:bg-violet-700 text-white font-bold text-xs flex items-center justify-center gap-1.5 shadow-sm transition"
                  >
                    <Download className="w-4 h-4" />
                    Download PDF
                  </button>
                  <button
                    onClick={() => {
                      const pdf = buildEmployeeMonthlyPdf(selectedEmployee);
                      openShareFlow(
                        `${selectedEmployee.name} — ${MONTH_NAMES[selectedMonth - 1]} ${selectedYear} Leave PDF`,
                        pdf,
                        selectedEmployee.phone
                      );
                    }}
                    className="py-2.5 px-3 rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white font-bold text-xs flex items-center justify-center gap-1.5 shadow-sm transition"
                  >
                    <Share2 className="w-4 h-4" />
                    Share on WhatsApp
                  </button>
                </div>
              </div>

              {/* Chronological Monthly Records */}
              <div className="rounded-2xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 p-3.5 space-y-2.5">
                <div className="flex items-center justify-between">
                  <h3 className="text-xs font-extrabold uppercase tracking-wide text-slate-600 dark:text-slate-300">
                    {MONTH_NAMES[selectedMonth - 1]} {selectedYear} Applications ({employeeMonthlyRecords.length})
                  </h3>
                  <button
                    onClick={() => openNewLeaveModal(selectedEmployee.id)}
                    className="text-xs font-bold text-violet-600 dark:text-violet-400 flex items-center gap-1"
                  >
                    <Plus className="w-3.5 h-3.5" /> Add Leave
                  </button>
                </div>

                {employeeMonthlyRecords.length === 0 ? (
                  <p className="text-xs text-slate-500 py-4 text-center">
                    No leave records for {selectedEmployee.name} in {MONTH_NAMES[selectedMonth - 1]} {selectedYear}.
                  </p>
                ) : (
                  <div className="space-y-2">
                    {employeeMonthlyRecords.map(({ record, monthDays }) => {
                      const meta = getLeaveMeta(record.leaveType, record.customTypeLabel);
                      const empStatusBadge =
                        record.status === 'APPROVED'
                          ? 'bg-emerald-100 text-emerald-800 dark:bg-emerald-950 dark:text-emerald-300'
                          : record.status === 'REJECTED'
                          ? 'bg-rose-100 text-rose-800 dark:bg-rose-950 dark:text-rose-300'
                          : record.status === 'PENDING'
                          ? 'bg-amber-100 text-amber-800 dark:bg-amber-950 dark:text-amber-300'
                          : 'bg-slate-100 text-slate-700 dark:bg-slate-800 dark:text-slate-300';
                      return (
                        <div key={record.id} className="rounded-xl border border-slate-200 dark:border-slate-800 p-2.5 flex items-start justify-between gap-2">
                          <div className="min-w-0">
                            <div className="flex items-center gap-1.5 flex-wrap">
                              <span className={`px-1.5 py-0.5 rounded text-[10px] font-bold ${meta.badgeClass}`}>
                                {meta.displayLabel}
                              </span>
                              <span className={`px-1.5 py-0.5 rounded text-[10px] font-extrabold ${empStatusBadge}`}>
                                {record.status}
                              </span>
                            </div>
                            <div className="text-xs font-bold text-slate-800 dark:text-slate-100 mt-1">
                              {record.fromDate === record.toDate ? record.fromDate : `${record.fromDate} → ${record.toDate}`}
                            </div>
                            <div className="text-[11px] text-slate-500 mt-0.5">{record.reason}</div>
                          </div>
                          <div className="flex flex-col items-end gap-1.5 shrink-0">
                            <span className="text-sm font-black text-violet-700 dark:text-violet-300 tabular-nums">
                              {formatDaysNum(monthDays)}d
                            </span>
                            <div className="flex items-center gap-1">
                              <button
                                onClick={() => {
                                  const slip = buildSingleSlipPdf(record);
                                  triggerBlobDownload(slip.blob, slip.fileName);
                                  showToast(`Downloaded ${slip.fileName}`);
                                }}
                                className="px-2 py-1 rounded-lg bg-slate-100 hover:bg-slate-200 dark:bg-slate-800 text-slate-700 dark:text-slate-200 text-[10px] font-bold flex items-center gap-1"
                                title={`Download ${record.status} Leave Slip PDF`}
                              >
                                <Download className="w-3 h-3" /> Slip
                              </button>
                              <button
                                onClick={() => {
                                  const slip = buildSingleSlipPdf(record);
                                  openShareFlow(
                                    `Share ${record.status} Leave Slip — ${record.employeeName}`,
                                    slip,
                                    selectedEmployee.phone
                                  );
                                }}
                                className="px-2 py-1 rounded-lg bg-emerald-600 hover:bg-emerald-700 text-white text-[10px] font-bold flex items-center gap-1"
                                title={`Share ${record.status} Leave Slip on WhatsApp`}
                              >
                                <Share2 className="w-3 h-3" /> WA
                              </button>
                            </div>
                          </div>
                        </div>
                      );
                    })}
                  </div>
                )}
              </div>
            </>
          ) : (
            <div className="rounded-2xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 p-6 text-center">
              <Users className="w-9 h-9 text-slate-400 mx-auto mb-2" />
              <p className="text-xs font-bold text-slate-600 dark:text-slate-300">Add employees in "Staff & Org" first to inspect monthly records.</p>
            </div>
          )}
        </div>
      )}

      {/* =====================================================================
          TAB 3: ORGANIZATION MONTHLY MATRIX
         ===================================================================== */}
      {activeTab === 'ORG_MONTH' && (
        <div className="space-y-3">
          {/* Month Switcher + Org Export */}
          <div className="rounded-2xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 p-3.5 space-y-3">
            <div className="flex items-center justify-between gap-2 bg-violet-50 dark:bg-violet-950/40 rounded-xl p-1.5 border border-violet-200/70 dark:border-violet-800/40">
              <button onClick={() => shiftMonth(-1)} className="p-2 rounded-lg text-violet-700 dark:text-violet-300">
                <ChevronLeft className="w-4 h-4" />
              </button>
              <div className="text-xs font-extrabold text-violet-900 dark:text-violet-200">
                {MONTH_NAMES[selectedMonth - 1]} {selectedYear} — Full Organization Register
              </div>
              <button onClick={() => shiftMonth(1)} className="p-2 rounded-lg text-violet-700 dark:text-violet-300">
                <ChevronRight className="w-4 h-4" />
              </button>
            </div>

            <div className="grid grid-cols-2 gap-2">
              <button
                onClick={() => {
                  const pdf = buildOrgMonthlyPdf();
                  triggerBlobDownload(pdf.blob, pdf.fileName);
                  showToast(`Downloaded ${pdf.fileName}`);
                }}
                className="py-2.5 px-3 rounded-xl bg-violet-600 hover:bg-violet-700 text-white font-bold text-xs flex items-center justify-center gap-1.5"
              >
                <Download className="w-4 h-4" />
                Download Org PDF
              </button>
              <button
                onClick={() => {
                  const pdf = buildOrgMonthlyPdf();
                  openShareFlow(
                    `${store.org.name} — ${MONTH_NAMES[selectedMonth - 1]} ${selectedYear} Register`,
                    pdf
                  );
                }}
                className="py-2.5 px-3 rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white font-bold text-xs flex items-center justify-center gap-1.5"
              >
                <Share2 className="w-4 h-4" />
                Share on WhatsApp
              </button>
            </div>
          </div>

          {/* Summary Table */}
          <div className="rounded-2xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 overflow-hidden">
            <div className="overflow-x-auto">
              <table className="w-full text-left border-collapse">
                <thead>
                  <tr className="bg-slate-100 dark:bg-slate-800 text-[10px] font-extrabold text-slate-600 dark:text-slate-300 uppercase">
                    <th className="py-2.5 px-3">Employee / Designation</th>
                    <th className="py-2.5 px-1.5 text-right">CL</th>
                    <th className="py-2.5 px-1.5 text-right">SL</th>
                    <th className="py-2.5 px-1.5 text-right">EL</th>
                    <th className="py-2.5 px-1.5 text-right">OD/HD</th>
                    <th className="py-2.5 px-1.5 text-right">LWP</th>
                    <th className="py-2.5 px-3 text-right">Total</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 dark:divide-slate-800 text-xs">
                  {orgMonthlyRows.length === 0 ? (
                    <tr>
                      <td colSpan={7} className="py-6 text-center text-slate-500 text-xs">
                        No employees added yet.
                      </td>
                    </tr>
                  ) : (
                    orgMonthlyRows.map((row) => (
                      <tr
                        key={row.emp.id}
                        onClick={() => {
                          setSelectedEmployeeId(row.emp.id);
                          setActiveTab('EMPLOYEE_MONTH');
                        }}
                        className="hover:bg-violet-50/60 dark:hover:bg-violet-950/30 cursor-pointer transition"
                      >
                        <td className="py-2.5 px-3">
                          <div className="font-bold text-slate-900 dark:text-white">{row.emp.name}</div>
                          <div className="text-[10px] text-slate-500">{row.emp.designation} • {row.emp.department}</div>
                        </td>
                        <td className="py-2.5 px-1.5 text-right tabular-nums">{formatDaysNum(row.cl)}</td>
                        <td className="py-2.5 px-1.5 text-right tabular-nums">{formatDaysNum(row.sl)}</td>
                        <td className="py-2.5 px-1.5 text-right tabular-nums">{formatDaysNum(row.el)}</td>
                        <td className="py-2.5 px-1.5 text-right tabular-nums">{formatDaysNum(row.od + row.hd)}</td>
                        <td className="py-2.5 px-1.5 text-right tabular-nums">{formatDaysNum(row.lwp + row.other)}</td>
                        <td className="py-2.5 px-3 text-right font-black text-violet-700 dark:text-violet-300 tabular-nums">
                          {formatDaysNum(row.total)}d
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </div>
          <p className="text-[11px] text-center text-slate-500">
            Tap any employee row to inspect full daily breakdown, balances & download individual PDF.
          </p>
        </div>
      )}

      {/* =====================================================================
          TAB 4: STAFF DIRECTORY & ORGANIZATION SETTINGS
         ===================================================================== */}
      {activeTab === 'STAFF_ORG' && (
        <div className="space-y-4">
          {/* Organization Profile Card */}
          <div className="rounded-2xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 p-4 space-y-3">
            <div className="flex items-center justify-between">
              <div className="flex items-center gap-2">
                <Building2 className="w-4 h-4 text-violet-600" />
                <h3 className="text-sm font-extrabold text-slate-900 dark:text-white">Organization Setup</h3>
              </div>
              <button
                onClick={() => {
                  const sample = getDemoSampleData();
                  setStore(sample);
                  setSelectedEmployeeId(sample.employees[0].id);
                  showToast('Sample Hospital/Org data loaded');
                }}
                className="text-[11px] font-bold text-violet-600 hover:underline"
              >
                Load Sample Data
              </button>
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
              <div>
                <label className="text-[10.5px] font-bold text-slate-500 uppercase">Organization Name</label>
                <input
                  type="text"
                  value={store.org.name}
                  onChange={(e) => setStore({ ...store, org: { ...store.org, name: e.target.value } })}
                  className="w-full mt-0.5 px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs font-semibold"
                />
              </div>
              <div>
                <label className="text-[10.5px] font-bold text-slate-500 uppercase">Organization Type</label>
                <select
                  value={store.org.category}
                  onChange={(e) => setStore({ ...store, org: { ...store.org, category: e.target.value as OrgCategory } })}
                  className="w-full mt-0.5 px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs font-semibold"
                >
                  {ORG_CATEGORIES.map((c) => <option key={c} value={c}>{c}</option>)}
                </select>
              </div>
              <div className="sm:col-span-2">
                <label className="text-[10.5px] font-bold text-slate-500 uppercase">Organization Logo (Shown on Leave Slips & PDFs)</label>
                <div className="mt-1 flex items-center gap-3 p-2.5 rounded-xl bg-slate-50 dark:bg-slate-800/70 border border-slate-200 dark:border-slate-700">
                  <div className="w-12 h-12 rounded-xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-700 flex items-center justify-center overflow-hidden shrink-0">
                    {store.org.logoDataUrl ? (
                      <img
                        src={store.org.logoDataUrl}
                        alt="Organization Logo Preview"
                        className="w-full h-full object-contain p-1"
                      />
                    ) : (
                      <ImageIcon className="w-5 h-5 text-slate-400" />
                    )}
                  </div>
                  <div className="min-w-0 flex-1">
                    <div className="flex items-center gap-2 flex-wrap">
                      <label className="px-3 py-1.5 rounded-lg bg-violet-600 hover:bg-violet-700 text-white text-[11px] font-bold flex items-center gap-1.5 cursor-pointer transition">
                        <Upload className="w-3.5 h-3.5" />
                        {store.org.logoDataUrl ? 'Change Logo' : 'Upload Logo'}
                        <input
                          type="file"
                          accept="image/*"
                          onChange={handleLogoUpload}
                          className="hidden"
                        />
                      </label>
                      {store.org.logoDataUrl && (
                        <button
                          type="button"
                          onClick={() => {
                            setStore((prev) => ({
                              ...prev,
                              org: { ...prev.org, logoDataUrl: undefined },
                            }));
                            showToast('Organization logo removed');
                          }}
                          className="px-2.5 py-1.5 rounded-lg bg-rose-50 hover:bg-rose-100 dark:bg-rose-950/50 text-rose-700 dark:text-rose-300 text-[11px] font-bold flex items-center gap-1"
                        >
                          <Trash2 className="w-3 h-3" /> Remove
                        </button>
                      )}
                    </div>
                    <p className="text-[10.5px] text-slate-500 mt-1">
                      PNG, JPG, WEBP or SVG — printed on Leave Application Slips & Monthly PDFs.
                    </p>
                  </div>
                </div>
              </div>
              <div>
                <label className="text-[10.5px] font-bold text-slate-500 uppercase">Address / Branch</label>
                <input
                  type="text"
                  value={store.org.address}
                  onChange={(e) => setStore({ ...store, org: { ...store.org, address: e.target.value } })}
                  className="w-full mt-0.5 px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs"
                />
              </div>
              <div>
                <label className="text-[10.5px] font-bold text-slate-500 uppercase">Weekend / Off-Day Rule</label>
                <select
                  value={store.org.weekendRule}
                  onChange={(e) => setStore({ ...store, org: { ...store.org, weekendRule: e.target.value as WeekendRule } })}
                  className="w-full mt-0.5 px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs font-semibold"
                >
                  <option value="SUNDAY_ONLY">Sunday Only (6-day week)</option>
                  <option value="SAT_SUN">Saturday & Sunday (5-day week)</option>
                  <option value="NONE">No Weekly Off (24/7 Shifts)</option>
                </select>
              </div>
              <div>
                <label className="text-[10.5px] font-bold text-slate-500 uppercase">Signatory / Approver Name</label>
                <input
                  type="text"
                  value={store.org.signatoryName}
                  onChange={(e) => setStore({ ...store, org: { ...store.org, signatoryName: e.target.value } })}
                  className="w-full mt-0.5 px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs"
                />
              </div>
              <div>
                <label className="text-[10.5px] font-bold text-slate-500 uppercase">Signatory Designation</label>
                <input
                  type="text"
                  value={store.org.signatoryTitle}
                  onChange={(e) => setStore({ ...store, org: { ...store.org, signatoryTitle: e.target.value } })}
                  className="w-full mt-0.5 px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs"
                />
              </div>
            </div>

            {/* Organization Quota Rules: Yearly & Monthly Configuration */}
            <div className="pt-3 border-t border-slate-200 dark:border-slate-800 space-y-2.5">
              <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
                <div>
                  <div className="text-xs font-extrabold text-slate-900 dark:text-white flex items-center gap-1.5">
                    <SlidersHorizontal className="w-3.5 h-3.5 text-violet-600" />
                    Organization Leave Quota Rules (Yearly & Monthly)
                  </div>
                  <p className="text-[10.5px] text-slate-500">
                    Set custom yearly & monthly limits according to your organization policy
                  </p>
                </div>

                {/* Quota Policy Mode Switcher */}
                <div className="inline-flex rounded-xl bg-slate-100 dark:bg-slate-800 p-0.5 border border-slate-200 dark:border-slate-700 self-start">
                  {(
                    [
                      { id: 'BOTH', label: 'Yearly + Monthly' },
                      { id: 'YEARLY', label: 'Yearly Only' },
                      { id: 'MONTHLY', label: 'Monthly Only' },
                    ] as const
                  ).map((modeOpt) => {
                    const active = store.org.quotaPolicyMode === modeOpt.id;
                    return (
                      <button
                        key={modeOpt.id}
                        onClick={() => setStore({ ...store, org: { ...store.org, quotaPolicyMode: modeOpt.id } })}
                        className={`px-2.5 py-1 rounded-lg text-[10.5px] font-bold transition ${
                          active
                            ? 'bg-violet-600 text-white shadow-xs'
                            : 'text-slate-600 dark:text-slate-300 hover:bg-white/60 dark:hover:bg-slate-700/60'
                        }`}
                      >
                        {modeOpt.label}
                      </button>
                    );
                  })}
                </div>
              </div>

              <div className="rounded-xl border border-slate-200 dark:border-slate-800 overflow-hidden bg-slate-50/70 dark:bg-slate-900/50">
                <div className="grid grid-cols-12 gap-2 px-3 py-2 bg-slate-100 dark:bg-slate-800/80 text-[10px] font-extrabold text-slate-500 uppercase">
                  <div className={store.org.quotaPolicyMode === 'BOTH' ? 'col-span-6' : 'col-span-7'}>Leave Category</div>
                  {store.org.quotaPolicyMode !== 'MONTHLY' && (
                    <div className={`${store.org.quotaPolicyMode === 'BOTH' ? 'col-span-3' : 'col-span-5'} text-center`}>
                      Yearly (d/yr)
                    </div>
                  )}
                  {store.org.quotaPolicyMode !== 'YEARLY' && (
                    <div className={`${store.org.quotaPolicyMode === 'BOTH' ? 'col-span-3' : 'col-span-5'} text-center`}>
                      Monthly (d/mo)
                    </div>
                  )}
                </div>

                <div className="divide-y divide-slate-200/70 dark:divide-slate-800">
                  {(
                    [
                      {
                        label: 'Casual Leave (CL)',
                        badgeClass: 'text-indigo-700 dark:text-indigo-300',
                        yKey: 'defaultCasualQuota',
                        mKey: 'defaultMonthlyCasualQuota',
                      },
                      {
                        label: 'Sick / Medical (SL)',
                        badgeClass: 'text-rose-700 dark:text-rose-300',
                        yKey: 'defaultSickQuota',
                        mKey: 'defaultMonthlySickQuota',
                      },
                      {
                        label: 'Earned / Annual (EL)',
                        badgeClass: 'text-emerald-700 dark:text-emerald-300',
                        yKey: 'defaultEarnedQuota',
                        mKey: 'defaultMonthlyEarnedQuota',
                      },
                      {
                        label: 'Official Duty (OD)',
                        badgeClass: 'text-sky-700 dark:text-sky-300',
                        yKey: 'defaultDutyQuota',
                        mKey: 'defaultMonthlyDutyQuota',
                      },
                      {
                        label: 'Half / Short / Other',
                        badgeClass: 'text-amber-700 dark:text-amber-300',
                        yKey: 'defaultOtherQuota',
                        mKey: 'defaultMonthlyOtherQuota',
                      },
                    ] as const
                  ).map((row) => (
                    <div key={row.yKey} className="grid grid-cols-12 gap-2 items-center px-3 py-2 text-xs">
                      <div className={`${store.org.quotaPolicyMode === 'BOTH' ? 'col-span-6' : 'col-span-7'} font-bold ${row.badgeClass}`}>
                        {row.label}
                      </div>
                      {store.org.quotaPolicyMode !== 'MONTHLY' && (
                        <div className={store.org.quotaPolicyMode === 'BOTH' ? 'col-span-3' : 'col-span-5'}>
                          <input
                            type="number"
                            min={0}
                            step="0.5"
                            value={store.org[row.yKey]}
                            onChange={(e) =>
                              setStore({
                                ...store,
                                org: { ...store.org, [row.yKey]: Math.max(0, Number(e.target.value) || 0) },
                              })
                            }
                            className="w-full px-2 py-1 rounded-lg bg-white dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs font-black text-center"
                          />
                        </div>
                      )}
                      {store.org.quotaPolicyMode !== 'YEARLY' && (
                        <div className={store.org.quotaPolicyMode === 'BOTH' ? 'col-span-3' : 'col-span-5'}>
                          <input
                            type="number"
                            min={0}
                            step="0.5"
                            value={store.org[row.mKey]}
                            onChange={(e) =>
                              setStore({
                                ...store,
                                org: { ...store.org, [row.mKey]: Math.max(0, Number(e.target.value) || 0) },
                              })
                            }
                            className="w-full px-2 py-1 rounded-lg bg-white dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs font-black text-center"
                          />
                        </div>
                      )}
                    </div>
                  ))}
                </div>
              </div>

              <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-2">
                <span className="text-[10.5px] text-slate-500">
                  New staff inherit these limits automatically. Individual staff can also be customized below.
                </span>
                <button
                  onClick={handleApplyOrgQuotasToAll}
                  className="px-3 py-1.5 rounded-xl bg-violet-100 hover:bg-violet-200 dark:bg-violet-950/70 dark:hover:bg-violet-900/70 text-violet-800 dark:text-violet-200 text-[11px] font-extrabold shrink-0 transition"
                >
                  Apply Rules to All Staff ({store.employees.length})
                </button>
              </div>
            </div>
          </div>

          {/* Persistent Employee Directory & Personal Leave Quotas */}
          {(() => {
            const deptOptions = Array.from(new Set(store.employees.map((e) => e.department).filter(Boolean)));
            const q = staffSearch.trim().toLowerCase();
            const filteredStaff = store.employees.filter((emp) => {
              if (staffDeptFilter !== 'ALL' && emp.department !== staffDeptFilter) return false;
              if (!q) return true;
              return (
                emp.name.toLowerCase().includes(q) ||
                emp.designation.toLowerCase().includes(q) ||
                emp.department.toLowerCase().includes(q) ||
                emp.empCode.toLowerCase().includes(q) ||
                emp.phone.toLowerCase().includes(q)
              );
            });
            const policy = store.org.quotaPolicyMode;
            const showYearly = policy === 'YEARLY' || policy === 'BOTH';
            const showMonthly = policy === 'MONTHLY' || policy === 'BOTH';
            const activeMonthShort = MONTH_NAMES[selectedMonth - 1].slice(0, 3);

            return (
              <div className="rounded-2xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 p-4 space-y-3">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div className="flex items-center gap-2 min-w-0">
                    <Users className="w-4 h-4 text-violet-600 shrink-0" />
                    <div className="min-w-0">
                      <h3 className="text-sm font-extrabold text-slate-900 dark:text-white truncate">
                        Persistent Employee List & Quotas ({store.employees.length})
                      </h3>
                      <p className="text-[10.5px] text-slate-500">
                        Custom yearly ({selectedYear}) & monthly ({activeMonthShort}) quotas linked to leave records
                      </p>
                    </div>
                  </div>
                  <div className="flex items-center gap-1.5 shrink-0">
                    <div className="flex items-center gap-0.5 rounded-xl bg-violet-50 dark:bg-violet-950/50 border border-violet-200/80 dark:border-violet-800/50 px-1 py-0.5">
                      <button onClick={() => shiftMonth(-1)} className="p-1 rounded text-violet-700 dark:text-violet-300" title="Previous Month">
                        <ChevronLeft className="w-3.5 h-3.5" />
                      </button>
                      <span className="text-[10.5px] font-extrabold text-violet-900 dark:text-violet-200 px-1">
                        {activeMonthShort} {selectedYear}
                      </span>
                      <button onClick={() => shiftMonth(1)} className="p-1 rounded text-violet-700 dark:text-violet-300" title="Next Month">
                        <ChevronRight className="w-3.5 h-3.5" />
                      </button>
                    </div>
                    <button
                      onClick={openNewEmployeeModal}
                      className="px-3 py-1.5 rounded-xl bg-violet-600 hover:bg-violet-700 text-white text-xs font-bold flex items-center gap-1 shrink-0"
                    >
                      <UserPlus className="w-3.5 h-3.5" /> Add Staff
                    </button>
                  </div>
                </div>

                {/* Staff Search & Department Filter */}
                {store.employees.length > 0 && (
                  <div className="grid grid-cols-1 sm:grid-cols-3 gap-2">
                    <div className="relative sm:col-span-2">
                      <Search className="w-3.5 h-3.5 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
                      <input
                        type="text"
                        value={staffSearch}
                        onChange={(e) => setStaffSearch(e.target.value)}
                        placeholder="Search employees by name, code, designation..."
                        className="w-full pl-8 pr-7 py-1.5 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs outline-hidden focus:ring-2 focus:ring-violet-500"
                      />
                      {staffSearch && (
                        <button onClick={() => setStaffSearch('')} className="absolute right-2 top-1/2 -translate-y-1/2 text-slate-400">
                          <X className="w-3.5 h-3.5" />
                        </button>
                      )}
                    </div>
                    <select
                      value={staffDeptFilter}
                      onChange={(e) => setStaffDeptFilter(e.target.value)}
                      className="px-2.5 py-1.5 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs font-semibold"
                    >
                      <option value="ALL">All Departments</option>
                      {deptOptions.map((d) => (
                        <option key={d} value={d}>{d}</option>
                      ))}
                    </select>
                  </div>
                )}

                {filteredStaff.length === 0 ? (
                  <p className="text-xs text-slate-500 py-4 text-center">
                    {store.employees.length === 0 ? 'No staff members added yet.' : 'No employees match your filter.'}
                  </p>
                ) : (
                  <div className="space-y-3">
                    {filteredStaff.map((emp) => {
                      const overview = computeEmployeeQuotaOverview(emp, store.leaves, selectedYear, selectedMonth);
                      const isExpanded = expandedEmpId === emp.id;
                      const isEditingQuotas = editingQuotasEmpId === emp.id;
                      const quotaCards: {
                        yField: EmployeeQuotaField;
                        mField: EmployeeQuotaField;
                        stat: QuotaBucketStats;
                        barClass: string;
                      }[] = [
                        { yField: 'casualQuota', mField: 'monthlyCasualQuota', stat: overview.buckets.CASUAL, barClass: 'bg-indigo-600' },
                        { yField: 'sickQuota', mField: 'monthlySickQuota', stat: overview.buckets.SICK, barClass: 'bg-rose-500' },
                        { yField: 'earnedQuota', mField: 'monthlyEarnedQuota', stat: overview.buckets.EARNED, barClass: 'bg-emerald-600' },
                        { yField: 'dutyQuota', mField: 'monthlyDutyQuota', stat: overview.buckets.DUTY, barClass: 'bg-sky-600' },
                        { yField: 'otherQuota', mField: 'monthlyOtherQuota', stat: overview.buckets.OTHER, barClass: 'bg-amber-500' },
                      ];

                      return (
                        <div
                          key={emp.id}
                          className="rounded-2xl border border-slate-200 dark:border-slate-800 bg-slate-50/50 dark:bg-slate-900/60 p-3.5 space-y-3"
                        >
                          {/* Header Row */}
                          <div className="flex items-start justify-between gap-2">
                            <div className="min-w-0">
                              <div className="flex items-center gap-1.5 flex-wrap">
                                <span className="px-1.5 py-0.5 rounded bg-violet-100 dark:bg-violet-950/70 text-[10px] font-extrabold text-violet-800 dark:text-violet-300">
                                  {emp.empCode}
                                </span>
                                <span className="text-sm font-extrabold text-slate-900 dark:text-white truncate">{emp.name}</span>
                                <span className="px-1.5 py-0.5 rounded bg-slate-200/80 dark:bg-slate-800 text-[10px] font-bold text-slate-700 dark:text-slate-300">
                                  {overview.linkedLeaves.length} {overview.linkedLeaves.length === 1 ? 'Leave' : 'Leaves'}
                                </span>
                              </div>
                              <div className="text-[11px] text-slate-500 mt-0.5 truncate">
                                {emp.designation} • {emp.department} {emp.phone ? `• ${emp.phone}` : ''}
                              </div>
                            </div>

                            <div className="flex items-center gap-1 shrink-0">
                              <button
                                onClick={() => setEditingQuotasEmpId(isEditingQuotas ? null : emp.id)}
                                className={`px-2 py-1 rounded-lg text-[10.5px] font-bold flex items-center gap-1 transition ${
                                  isEditingQuotas
                                    ? 'bg-violet-600 text-white'
                                    : 'bg-white dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-200'
                                }`}
                                title="Edit personal yearly & monthly leave quotas"
                              >
                                <SlidersHorizontal className="w-3 h-3" />
                                {isEditingQuotas ? 'Done' : 'Quotas'}
                              </button>
                              <button
                                onClick={() => openEditEmployeeModal(emp)}
                                className="p-1.5 rounded-lg text-slate-500 hover:bg-white dark:hover:bg-slate-800"
                                title="Edit Employee Details"
                              >
                                <Edit3 className="w-3.5 h-3.5" />
                              </button>
                              <button
                                onClick={() => handleDeleteEmployee(emp.id)}
                                className="p-1.5 rounded-lg text-rose-500 hover:bg-rose-50 dark:hover:bg-rose-950/50"
                                title="Delete Employee"
                              >
                                <Trash2 className="w-3.5 h-3.5" />
                              </button>
                            </div>
                          </div>

                          {/* Personal Quotas Grid with Live Yearly & Monthly Usage */}
                          <div className="grid grid-cols-2 sm:grid-cols-5 gap-2">
                            {quotaCards.map(({ yField, mField, stat, barClass }) => {
                              const yQuota = stat.quota ?? 0;
                              const yPct = yQuota > 0 ? Math.min(100, Math.round((stat.approved / yQuota) * 100)) : 0;
                              const yOver = showYearly && stat.remaining !== null && stat.remaining < 0;

                              const mQuota = stat.monthlyQuota ?? 0;
                              const mPct = mQuota > 0 ? Math.min(100, Math.round((stat.monthlyApproved / mQuota) * 100)) : 0;
                              const mOver = showMonthly && stat.monthlyRemaining !== null && stat.monthlyRemaining < 0;
                              const anyOver = yOver || mOver;

                              return (
                                <div
                                  key={yField}
                                  className={`rounded-xl p-2 bg-white dark:bg-slate-900 border ${
                                    anyOver
                                      ? 'border-rose-300 dark:border-rose-800'
                                      : 'border-slate-200/80 dark:border-slate-800'
                                  }`}
                                >
                                  <div className="flex items-center justify-between gap-1">
                                    <span className="text-[10px] font-bold text-slate-500 uppercase truncate">
                                      {stat.label}
                                    </span>
                                    {anyOver && <AlertTriangle className="w-3 h-3 text-rose-500 shrink-0" />}
                                  </div>

                                  {isEditingQuotas ? (
                                    <div className="space-y-1.5 mt-1.5">
                                      {showYearly && (
                                        <div>
                                          <div className="text-[9px] font-bold text-slate-400 uppercase mb-0.5">Yearly (/yr)</div>
                                          <div className="flex items-center justify-between gap-1">
                                            <button
                                              onClick={() => handleInlineQuotaUpdate(emp.id, yField, yQuota - 1)}
                                              className="w-5 h-5 rounded bg-slate-100 dark:bg-slate-800 text-xs font-black hover:bg-slate-200"
                                            >
                                              -
                                            </button>
                                            <input
                                              type="number"
                                              min={0}
                                              step="0.5"
                                              value={yQuota}
                                              onChange={(e) => handleInlineQuotaUpdate(emp.id, yField, Number(e.target.value) || 0)}
                                              className="w-10 text-center text-xs font-black bg-slate-50 dark:bg-slate-800 rounded py-0.5 border border-slate-200 dark:border-slate-700"
                                            />
                                            <button
                                              onClick={() => handleInlineQuotaUpdate(emp.id, yField, yQuota + 1)}
                                              className="w-5 h-5 rounded bg-slate-100 dark:bg-slate-800 text-xs font-black hover:bg-slate-200"
                                            >
                                              +
                                            </button>
                                          </div>
                                        </div>
                                      )}
                                      {showMonthly && (
                                        <div>
                                          <div className="text-[9px] font-bold text-violet-500 uppercase mb-0.5">Monthly (/mo)</div>
                                          <div className="flex items-center justify-between gap-1">
                                            <button
                                              onClick={() => handleInlineQuotaUpdate(emp.id, mField, mQuota - 0.5)}
                                              className="w-5 h-5 rounded bg-slate-100 dark:bg-slate-800 text-xs font-black hover:bg-slate-200"
                                            >
                                              -
                                            </button>
                                            <input
                                              type="number"
                                              min={0}
                                              step="0.5"
                                              value={mQuota}
                                              onChange={(e) => handleInlineQuotaUpdate(emp.id, mField, Number(e.target.value) || 0)}
                                              className="w-10 text-center text-xs font-black bg-slate-50 dark:bg-slate-800 rounded py-0.5 border border-slate-200 dark:border-slate-700"
                                            />
                                            <button
                                              onClick={() => handleInlineQuotaUpdate(emp.id, mField, mQuota + 0.5)}
                                              className="w-5 h-5 rounded bg-slate-100 dark:bg-slate-800 text-xs font-black hover:bg-slate-200"
                                            >
                                              +
                                            </button>
                                          </div>
                                        </div>
                                      )}
                                    </div>
                                  ) : (
                                    <div className="space-y-1.5 mt-1">
                                      {showYearly && (
                                        <div>
                                          <div className="flex items-baseline justify-between gap-1">
                                            <span className="text-[11px] font-black text-slate-900 dark:text-white tabular-nums">
                                              {showMonthly ? 'Yr ' : ''}{formatDaysNum(stat.approved)}/{formatDaysNum(yQuota)}d
                                            </span>
                                            <span
                                              className={`text-[9.5px] font-bold tabular-nums ${
                                                yOver ? 'text-rose-600' : 'text-emerald-600 dark:text-emerald-400'
                                              }`}
                                            >
                                              {yOver
                                                ? `-${formatDaysNum(Math.abs(stat.remaining || 0))}d`
                                                : `${formatDaysNum(stat.remaining || 0)}d`}
                                            </span>
                                          </div>
                                          <div className="h-1.5 w-full rounded-full bg-slate-100 dark:bg-slate-800 overflow-hidden mt-0.5">
                                            <div
                                              className={`h-full rounded-full transition-all ${yOver ? 'bg-rose-500' : barClass}`}
                                              style={{ width: `${yOver ? 100 : yPct}%` }}
                                            />
                                          </div>
                                        </div>
                                      )}
                                      {showMonthly && (
                                        <div>
                                          <div className="flex items-baseline justify-between gap-1">
                                            <span className="text-[10.5px] font-extrabold text-violet-800 dark:text-violet-300 tabular-nums">
                                              {activeMonthShort} {formatDaysNum(stat.monthlyApproved)}/{formatDaysNum(mQuota)}d
                                            </span>
                                            <span
                                              className={`text-[9.5px] font-bold tabular-nums ${
                                                mOver ? 'text-rose-600' : 'text-slate-500 dark:text-slate-400'
                                              }`}
                                            >
                                              {mOver
                                                ? `-${formatDaysNum(Math.abs(stat.monthlyRemaining || 0))}d`
                                                : `${formatDaysNum(stat.monthlyRemaining || 0)}d`}
                                            </span>
                                          </div>
                                          <div className="h-1 w-full rounded-full bg-slate-100 dark:bg-slate-800 overflow-hidden mt-0.5">
                                            <div
                                              className={`h-full rounded-full transition-all ${mOver ? 'bg-rose-500' : 'bg-violet-500'}`}
                                              style={{ width: `${mOver ? 100 : mPct}%` }}
                                            />
                                          </div>
                                        </div>
                                      )}
                                    </div>
                                  )}
                                </div>
                              );
                            })}
                          </div>

                          {/* Linked Leaves Footer Bar & Expandable History */}
                          <div className="flex items-center justify-between gap-2 pt-0.5 flex-wrap">
                            <button
                              onClick={() => setExpandedEmpId(isExpanded ? null : emp.id)}
                              className="text-[11px] font-bold text-violet-700 dark:text-violet-300 flex items-center gap-1 hover:underline"
                            >
                              <Link2 className="w-3.5 h-3.5" />
                              Linked Leave Applications ({overview.linkedLeaves.length})
                              {isExpanded ? <ChevronUp className="w-3.5 h-3.5" /> : <ChevronDown className="w-3.5 h-3.5" />}
                            </button>

                            <div className="flex items-center gap-1.5">
                              <button
                                onClick={() => openNewLeaveModal(emp.id)}
                                className="px-2.5 py-1 rounded-lg bg-violet-600 hover:bg-violet-700 text-white text-[10.5px] font-bold flex items-center gap-1"
                              >
                                <Plus className="w-3 h-3" /> Apply Leave
                              </button>
                              <button
                                onClick={() => {
                                  setSelectedEmployeeId(emp.id);
                                  setActiveTab('EMPLOYEE_MONTH');
                                }}
                                className="px-2.5 py-1 rounded-lg bg-violet-100 dark:bg-violet-950/60 text-violet-700 dark:text-violet-300 text-[10.5px] font-bold"
                              >
                                Monthly PDF
                              </button>
                            </div>
                          </div>

                          {isExpanded && (
                            <div className="rounded-xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 p-2.5 space-y-1.5">
                              {overview.linkedLeaves.length === 0 ? (
                                <p className="text-[11px] text-slate-500 text-center py-2">
                                  No leave applications linked to {emp.name} yet.
                                </p>
                              ) : (
                                overview.linkedLeaves.map((rec) => {
                                  const meta = getLeaveMeta(rec.leaveType, rec.customTypeLabel);
                                  const bKey = getQuotaBucketForLeaveType(rec.leaveType);
                                  const bStat = overview.buckets[bKey];
                                  return (
                                    <div
                                      key={rec.id}
                                      className="flex items-center justify-between gap-2 text-[11px] py-1.5 px-2 rounded-lg hover:bg-slate-50 dark:hover:bg-slate-800/60 border border-slate-100 dark:border-slate-800"
                                    >
                                      <div className="min-w-0">
                                        <div className="flex items-center gap-1.5 flex-wrap">
                                          <span className={`px-1.5 py-0.5 rounded text-[9.5px] font-bold ${meta.badgeClass}`}>
                                            {meta.shortCode} • {meta.displayLabel}
                                          </span>
                                          <span className="font-bold text-slate-800 dark:text-slate-100">
                                            {rec.fromDate === rec.toDate ? rec.fromDate : `${rec.fromDate} → ${rec.toDate}`}
                                          </span>
                                          <span className="text-[10px] font-semibold text-slate-500">[{rec.status}]</span>
                                        </div>
                                        <div className="text-[10.5px] text-slate-500 truncate mt-0.5">
                                          {rec.reason}
                                          {bStat.quota !== null && (
                                            <> • Quota: {formatDaysNum(bStat.approved)}/{bStat.quota}d</>
                                          )}
                                        </div>
                                      </div>
                                      <div className="flex items-center gap-1 shrink-0">
                                        <span className="font-black text-violet-700 dark:text-violet-300 tabular-nums">
                                          {formatDaysNum(rec.days)}d
                                        </span>
                                        <button
                                          onClick={() => openEditLeaveModal(rec)}
                                          className="p-1 rounded text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800"
                                          title="Edit linked leave record"
                                        >
                                          <Edit3 className="w-3 h-3" />
                                        </button>
                                      </div>
                                    </div>
                                  );
                                })
                              )}
                            </div>
                          )}
                        </div>
                      );
                    })}
                  </div>
                )}
              </div>
            );
          })()}
        </div>
      )}

      {/* =====================================================================
          MODAL: RECORD / EDIT LEAVE APPLICATION
         ===================================================================== */}
      {showLeaveModal && (
        <div className="fixed inset-0 z-50 bg-slate-950/60 backdrop-blur-xs flex items-end sm:items-center justify-center p-0 sm:p-4">
          <div className="w-full max-w-lg max-h-[92vh] overflow-y-auto bg-white dark:bg-slate-900 rounded-t-3xl sm:rounded-3xl border border-slate-200 dark:border-slate-800 shadow-2xl p-4 sm:p-5 space-y-3">
            <div className="flex items-center justify-between border-b border-slate-200 dark:border-slate-800 pb-2.5">
              <h3 className="text-base font-extrabold text-slate-900 dark:text-white">
                {editingLeaveId ? 'Edit Leave Application' : 'Record Daily Leave Application'}
              </h3>
              <button onClick={() => setShowLeaveModal(false)} className="p-1.5 rounded-xl hover:bg-slate-100 dark:hover:bg-slate-800">
                <X className="w-4 h-4" />
              </button>
            </div>

            {/* Employee Picker OR Quick Add */}
            <div className="space-y-2">
              <label className="text-[11px] font-bold text-slate-500 uppercase">Employee (Name & Designation)</label>
              <select
                value={lvEmpId}
                onChange={(e) => setLvEmpId(e.target.value)}
                className="w-full px-3 py-2.5 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs font-bold"
              >
                <option value="">+ Quick Add New Employee Below...</option>
                {store.employees.map((e) => (
                  <option key={e.id} value={e.id}>
                    {e.name} — {e.designation} ({e.department})
                  </option>
                ))}
              </select>

              {!lvEmpId && (
                <div className="grid grid-cols-1 sm:grid-cols-3 gap-2 p-2.5 rounded-xl bg-violet-50 dark:bg-violet-950/30 border border-violet-200 dark:border-violet-800/40">
                  <input
                    type="text"
                    placeholder="Employee Full Name *"
                    value={lvQuickName}
                    onChange={(e) => setLvQuickName(e.target.value)}
                    className="px-2.5 py-2 rounded-lg bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-700 text-xs"
                  />
                  <input
                    type="text"
                    placeholder="Designation *"
                    value={lvQuickDesig}
                    onChange={(e) => setLvQuickDesig(e.target.value)}
                    className="px-2.5 py-2 rounded-lg bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-700 text-xs"
                  />
                  <input
                    type="text"
                    placeholder="Department"
                    value={lvQuickDept}
                    onChange={(e) => setLvQuickDept(e.target.value)}
                    className="px-2.5 py-2 rounded-lg bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-700 text-xs"
                  />
                </div>
              )}
            </div>

            {/* Leave Type */}
            <div className="grid grid-cols-2 gap-2">
              <div>
                <label className="text-[11px] font-bold text-slate-500 uppercase">Leave Type</label>
                <select
                  value={lvType}
                  onChange={(e) => {
                    setLvType(e.target.value as LeaveTypeKey);
                    setLvDaysManual('');
                  }}
                  className="w-full mt-0.5 px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs font-bold"
                >
                  {LEAVE_TYPES.map((t) => (
                    <option key={t.key} value={t.key}>{t.shortCode} — {t.label}</option>
                  ))}
                </select>
              </div>
              <div>
                <label className="text-[11px] font-bold text-slate-500 uppercase">Approval Status</label>
                <select
                  value={lvStatus}
                  onChange={(e) => setLvStatus(e.target.value as LeaveStatus)}
                  className="w-full mt-0.5 px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs font-bold"
                >
                  <option value="APPROVED">Approved</option>
                  <option value="PENDING">Pending Approval</option>
                  <option value="REJECTED">Rejected</option>
                  <option value="CANCELLED">Cancelled</option>
                </select>
              </div>
            </div>

            {lvType === 'CUSTOM' && (
              <div>
                <label className="text-[11px] font-bold text-slate-500 uppercase">Custom Leave Type Name</label>
                <input
                  type="text"
                  placeholder="e.g., Study Leave, Ex-Pakistan Leave, Hajj Leave"
                  value={lvCustomType}
                  onChange={(e) => setLvCustomType(e.target.value)}
                  className="w-full mt-0.5 px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs"
                />
              </div>
            )}

            {/* Live Linked Personal Quota Preview inside Leave Application Form */}
            {(() => {
              const targetEmp = store.employees.find((e) => e.id === lvEmpId);
              if (!targetEmp) return null;
              const targetYear = Number(lvFromDate.slice(0, 4)) || selectedYear;
              const targetMonth = Number(lvFromDate.slice(5, 7)) || selectedMonth;
              const overview = computeEmployeeQuotaOverview(targetEmp, store.leaves, targetYear, targetMonth, editingLeaveId);
              const bucketKey = getQuotaBucketForLeaveType(lvType);
              const stat = overview.buckets[bucketKey];
              const policy = store.org.quotaPolicyMode;
              const showY = policy === 'YEARLY' || policy === 'BOTH';
              const showM = policy === 'MONTHLY' || policy === 'BOTH';
              const countsTowardQuota = lvStatus === 'APPROVED' || lvStatus === 'PENDING';

              const projYearUsed = countsTowardQuota ? Math.round((stat.approved + effectiveFormDays) * 10) / 10 : stat.approved;
              const projYearRem = stat.quota !== null ? Math.round((stat.quota - projYearUsed) * 10) / 10 : null;
              const exceedsYear = showY && projYearRem !== null && projYearRem < 0;

              const projMonthUsed = countsTowardQuota ? Math.round((stat.monthlyApproved + effectiveFormDays) * 10) / 10 : stat.monthlyApproved;
              const projMonthRem = stat.monthlyQuota !== null ? Math.round((stat.monthlyQuota - projMonthUsed) * 10) / 10 : null;
              const exceedsMonth = showM && projMonthRem !== null && projMonthRem < 0;
              const exceeds = exceedsYear || exceedsMonth;

              return (
                <div
                  className={`rounded-xl p-2.5 border text-xs space-y-1.5 ${
                    exceeds
                      ? 'bg-rose-50 dark:bg-rose-950/40 border-rose-200 dark:border-rose-800/60'
                      : 'bg-violet-50/70 dark:bg-violet-950/30 border-violet-200 dark:border-violet-800/40'
                  }`}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-extrabold text-[11px] flex items-center gap-1 text-slate-800 dark:text-slate-100">
                      <Link2 className="w-3.5 h-3.5 text-violet-600" />
                      {targetEmp.name} — {stat.label} Quotas
                    </span>
                    <span className="text-[10px] font-bold text-slate-500">
                      {MONTH_NAMES[targetMonth - 1].slice(0, 3)} {targetYear}
                    </span>
                  </div>
                  {stat.quota !== null ? (
                    <div className="space-y-1">
                      {showM && (
                        <div className="flex items-center justify-between text-[11px] text-slate-600 dark:text-slate-300">
                          <span>
                            Monthly ({MONTH_NAMES[targetMonth - 1].slice(0, 3)}): <strong>{formatDaysNum(projMonthUsed)} / {formatDaysNum(stat.monthlyQuota ?? 0)}d</strong>
                          </span>
                          <span className={`font-black ${exceedsMonth ? 'text-rose-600' : 'text-emerald-600 dark:text-emerald-400'}`}>
                            {exceedsMonth
                              ? `Exceeds monthly by ${formatDaysNum(Math.abs(projMonthRem || 0))}d`
                              : `${formatDaysNum(projMonthRem || 0)}d left`}
                          </span>
                        </div>
                      )}
                      {showY && (
                        <div className="flex items-center justify-between text-[11px] text-slate-600 dark:text-slate-300">
                          <span>
                            Yearly ({targetYear}): <strong>{formatDaysNum(projYearUsed)} / {formatDaysNum(stat.quota)}d</strong>
                          </span>
                          <span className={`font-black ${exceedsYear ? 'text-rose-600' : 'text-emerald-600 dark:text-emerald-400'}`}>
                            {exceedsYear
                              ? `Exceeds yearly by ${formatDaysNum(Math.abs(projYearRem || 0))}d`
                              : `${formatDaysNum(projYearRem || 0)}d left`}
                          </span>
                        </div>
                      )}
                    </div>
                  ) : (
                    <p className="text-[11px] text-slate-500">Leave Without Pay does not deduct from paid leave quotas.</p>
                  )}
                </div>
              );
            })()}

            {/* Dates & Days Calculation */}
            <div className="grid grid-cols-2 gap-2">
              <div>
                <label className="text-[11px] font-bold text-slate-500 uppercase">From Date</label>
                <input
                  type="date"
                  value={lvFromDate}
                  onChange={(e) => {
                    const v = e.target.value;
                    setLvFromDate(v);
                    if (lvToDate < v || lvType === 'HALF_DAY' || lvType === 'SHORT') setLvToDate(v);
                    setLvDaysManual('');
                  }}
                  className="w-full mt-0.5 px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs font-semibold"
                />
              </div>
              <div>
                <label className="text-[11px] font-bold text-slate-500 uppercase">To Date</label>
                <input
                  type="date"
                  value={lvToDate}
                  min={lvFromDate}
                  onChange={(e) => {
                    setLvToDate(e.target.value);
                    setLvDaysManual('');
                  }}
                  className="w-full mt-0.5 px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs font-semibold"
                />
              </div>
            </div>

            <div className="flex items-center justify-between gap-2 rounded-xl bg-slate-50 dark:bg-slate-800/70 p-2.5 border border-slate-200 dark:border-slate-700">
              <label className="flex items-center gap-2 text-xs font-semibold text-slate-700 dark:text-slate-300 cursor-pointer">
                <input
                  type="checkbox"
                  checked={lvExcludeWeekends}
                  onChange={(e) => {
                    setLvExcludeWeekends(e.target.checked);
                    setLvDaysManual('');
                  }}
                  className="rounded text-violet-600"
                />
                Exclude weekly off days
              </label>
              <div className="flex items-center gap-1.5">
                <span className="text-[11px] text-slate-500 font-semibold">Days:</span>
                <input
                  type="number"
                  step="0.25"
                  min="0.25"
                  value={lvDaysManual !== '' ? lvDaysManual : autoCalcDays}
                  onChange={(e) => setLvDaysManual(e.target.value)}
                  className="w-16 px-2 py-1 rounded-lg bg-white dark:bg-slate-900 border border-slate-300 dark:border-slate-600 text-xs font-black text-center text-violet-700 dark:text-violet-300"
                />
              </div>
            </div>

            <div>
              <label className="text-[11px] font-bold text-slate-500 uppercase">Detailed Reason / Remarks</label>
              <textarea
                rows={2}
                placeholder="Reason for leave, medical certificate note, urgent work..."
                value={lvReason}
                onChange={(e) => setLvReason(e.target.value)}
                className="w-full mt-0.5 px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs"
              />
            </div>

            <div className="grid grid-cols-2 gap-2">
              <div>
                <label className="text-[11px] font-bold text-slate-500 uppercase">Reliever / Covering Staff</label>
                <input
                  type="text"
                  placeholder="Optional duty reliever"
                  value={lvReliever}
                  onChange={(e) => setLvReliever(e.target.value)}
                  className="w-full mt-0.5 px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs"
                />
              </div>
              <div>
                <label className="text-[11px] font-bold text-slate-500 uppercase">Approved / Logged By</label>
                <input
                  type="text"
                  value={lvApprover}
                  onChange={(e) => setLvApprover(e.target.value)}
                  className="w-full mt-0.5 px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs"
                />
              </div>
            </div>

            <div className="flex items-center justify-end gap-2 pt-2">
              <button
                onClick={() => setShowLeaveModal(false)}
                className="px-4 py-2 rounded-xl bg-slate-100 dark:bg-slate-800 text-xs font-bold text-slate-700 dark:text-slate-300"
              >
                Cancel
              </button>
              <button
                onClick={handleSaveLeave}
                className="px-5 py-2 rounded-xl bg-violet-600 hover:bg-violet-700 text-white text-xs font-extrabold shadow-sm"
              >
                {editingLeaveId ? 'Save Changes' : 'Save Leave Application'}
              </button>
            </div>
          </div>
        </div>
      )}

      {/* =====================================================================
          MODAL: ADD / EDIT EMPLOYEE
         ===================================================================== */}
      {showEmployeeModal && (
        <div className="fixed inset-0 z-50 bg-slate-950/60 backdrop-blur-xs flex items-end sm:items-center justify-center p-0 sm:p-4">
          <div className="w-full max-w-md max-h-[92vh] overflow-y-auto bg-white dark:bg-slate-900 rounded-t-3xl sm:rounded-3xl border border-slate-200 dark:border-slate-800 shadow-2xl p-4 sm:p-5 space-y-3">
            <div className="flex items-center justify-between border-b border-slate-200 dark:border-slate-800 pb-2.5">
              <h3 className="text-base font-extrabold text-slate-900 dark:text-white">
                {editingEmployeeId ? 'Edit Employee Profile' : 'Add Organization Employee'}
              </h3>
              <button onClick={() => setShowEmployeeModal(false)} className="p-1.5 rounded-xl hover:bg-slate-100 dark:hover:bg-slate-800">
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="grid grid-cols-2 gap-2">
              <div>
                <label className="text-[11px] font-bold text-slate-500 uppercase">Emp ID / Code</label>
                <input type="text" value={empCode} onChange={(e) => setEmpCode(e.target.value)} className="w-full mt-0.5 px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs font-bold" />
              </div>
              <div>
                <label className="text-[11px] font-bold text-slate-500 uppercase">WhatsApp / Phone</label>
                <input type="text" placeholder="e.g. 923001234567" value={empPhone} onChange={(e) => setEmpPhone(e.target.value)} className="w-full mt-0.5 px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs" />
              </div>
            </div>

            <div>
              <label className="text-[11px] font-bold text-slate-500 uppercase">Full Name *</label>
              <input type="text" placeholder="e.g., Muhammad Ali" value={empName} onChange={(e) => setEmpName(e.target.value)} className="w-full mt-0.5 px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs font-bold" />
            </div>

            <div className="grid grid-cols-2 gap-2">
              <div>
                <label className="text-[11px] font-bold text-slate-500 uppercase">Designation *</label>
                <input type="text" placeholder="e.g., Lecturer / Nurse" value={empDesig} onChange={(e) => setEmpDesig(e.target.value)} className="w-full mt-0.5 px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs" />
              </div>
              <div>
                <label className="text-[11px] font-bold text-slate-500 uppercase">Department / Unit</label>
                <input type="text" placeholder="e.g., Science / OPD" value={empDept} onChange={(e) => setEmpDept(e.target.value)} className="w-full mt-0.5 px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs" />
              </div>
            </div>

            <div className="space-y-2.5 pt-1">
              <div className="flex items-center justify-between gap-2">
                <label className="text-[10.5px] font-bold text-slate-500 uppercase">
                  Personal Leave Quotas
                </label>
                <button
                  type="button"
                  onClick={() => {
                    setEmpCasualQ(String(store.org.defaultCasualQuota));
                    setEmpSickQ(String(store.org.defaultSickQuota));
                    setEmpEarnedQ(String(store.org.defaultEarnedQuota));
                    setEmpDutyQ(String(store.org.defaultDutyQuota));
                    setEmpOtherQ(String(store.org.defaultOtherQuota));
                    setEmpMonthlyCasualQ(String(store.org.defaultMonthlyCasualQuota));
                    setEmpMonthlySickQ(String(store.org.defaultMonthlySickQuota));
                    setEmpMonthlyEarnedQ(String(store.org.defaultMonthlyEarnedQuota));
                    setEmpMonthlyDutyQ(String(store.org.defaultMonthlyDutyQuota));
                    setEmpMonthlyOtherQ(String(store.org.defaultMonthlyOtherQuota));
                  }}
                  className="text-[10.5px] font-bold text-violet-600 hover:underline"
                >
                  Use Org Defaults
                </button>
              </div>

              {store.org.quotaPolicyMode !== 'MONTHLY' && (
                <div className="space-y-1">
                  <div className="text-[10px] font-bold text-slate-500 uppercase">Yearly Quotas (Days / Year)</div>
                  <div className="grid grid-cols-5 gap-1.5">
                    <div>
                      <label className="text-[9.5px] font-bold text-indigo-600 uppercase block text-center">Casual</label>
                      <input type="number" min={0} step="0.5" value={empCasualQ} onChange={(e) => setEmpCasualQ(e.target.value)} className="w-full mt-0.5 px-1.5 py-1.5 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs font-bold text-center" />
                    </div>
                    <div>
                      <label className="text-[9.5px] font-bold text-rose-600 uppercase block text-center">Sick</label>
                      <input type="number" min={0} step="0.5" value={empSickQ} onChange={(e) => setEmpSickQ(e.target.value)} className="w-full mt-0.5 px-1.5 py-1.5 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs font-bold text-center" />
                    </div>
                    <div>
                      <label className="text-[9.5px] font-bold text-emerald-600 uppercase block text-center">Earned</label>
                      <input type="number" min={0} step="0.5" value={empEarnedQ} onChange={(e) => setEmpEarnedQ(e.target.value)} className="w-full mt-0.5 px-1.5 py-1.5 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs font-bold text-center" />
                    </div>
                    <div>
                      <label className="text-[9.5px] font-bold text-sky-600 uppercase block text-center">Duty</label>
                      <input type="number" min={0} step="0.5" value={empDutyQ} onChange={(e) => setEmpDutyQ(e.target.value)} className="w-full mt-0.5 px-1.5 py-1.5 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs font-bold text-center" />
                    </div>
                    <div>
                      <label className="text-[9.5px] font-bold text-amber-600 uppercase block text-center">Other</label>
                      <input type="number" min={0} step="0.5" value={empOtherQ} onChange={(e) => setEmpOtherQ(e.target.value)} className="w-full mt-0.5 px-1.5 py-1.5 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs font-bold text-center" />
                    </div>
                  </div>
                </div>
              )}

              {store.org.quotaPolicyMode !== 'YEARLY' && (
                <div className="space-y-1">
                  <div className="text-[10px] font-bold text-violet-600 dark:text-violet-400 uppercase">Monthly Quotas (Days / Month)</div>
                  <div className="grid grid-cols-5 gap-1.5">
                    <div>
                      <label className="text-[9.5px] font-bold text-indigo-600 uppercase block text-center">Casual</label>
                      <input type="number" min={0} step="0.5" value={empMonthlyCasualQ} onChange={(e) => setEmpMonthlyCasualQ(e.target.value)} className="w-full mt-0.5 px-1.5 py-1.5 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs font-bold text-center" />
                    </div>
                    <div>
                      <label className="text-[9.5px] font-bold text-rose-600 uppercase block text-center">Sick</label>
                      <input type="number" min={0} step="0.5" value={empMonthlySickQ} onChange={(e) => setEmpMonthlySickQ(e.target.value)} className="w-full mt-0.5 px-1.5 py-1.5 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs font-bold text-center" />
                    </div>
                    <div>
                      <label className="text-[9.5px] font-bold text-emerald-600 uppercase block text-center">Earned</label>
                      <input type="number" min={0} step="0.5" value={empMonthlyEarnedQ} onChange={(e) => setEmpMonthlyEarnedQ(e.target.value)} className="w-full mt-0.5 px-1.5 py-1.5 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs font-bold text-center" />
                    </div>
                    <div>
                      <label className="text-[9.5px] font-bold text-sky-600 uppercase block text-center">Duty</label>
                      <input type="number" min={0} step="0.5" value={empMonthlyDutyQ} onChange={(e) => setEmpMonthlyDutyQ(e.target.value)} className="w-full mt-0.5 px-1.5 py-1.5 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs font-bold text-center" />
                    </div>
                    <div>
                      <label className="text-[9.5px] font-bold text-amber-600 uppercase block text-center">Other</label>
                      <input type="number" min={0} step="0.5" value={empMonthlyOtherQ} onChange={(e) => setEmpMonthlyOtherQ(e.target.value)} className="w-full mt-0.5 px-1.5 py-1.5 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs font-bold text-center" />
                    </div>
                  </div>
                </div>
              )}
            </div>

            <div className="flex items-center justify-end gap-2 pt-2">
              <button onClick={() => setShowEmployeeModal(false)} className="px-4 py-2 rounded-xl bg-slate-100 dark:bg-slate-800 text-xs font-bold">
                Cancel
              </button>
              <button onClick={handleSaveEmployee} className="px-5 py-2 rounded-xl bg-violet-600 hover:bg-violet-700 text-white text-xs font-extrabold">
                Save Employee
              </button>
            </div>
          </div>
        </div>
      )}

      {/* =====================================================================
          MODAL: WHATSAPP & PDF SHARE SHEET
         ===================================================================== */}
      {sharePayload && (
        <div className="fixed inset-0 z-50 bg-slate-950/60 backdrop-blur-xs flex items-end sm:items-center justify-center p-0 sm:p-4">
          <div className="w-full max-w-md bg-white dark:bg-slate-900 rounded-t-3xl sm:rounded-3xl border border-slate-200 dark:border-slate-800 shadow-2xl p-5 space-y-3.5">
            <div className="flex items-center justify-between border-b border-slate-200 dark:border-slate-800 pb-2.5">
              <h3 className="text-sm font-extrabold text-slate-900 dark:text-white truncate pr-2">
                {sharePayload.title}
              </h3>
              <button onClick={() => setSharePayload(null)} className="p-1.5 rounded-xl hover:bg-slate-100 dark:hover:bg-slate-800">
                <X className="w-4 h-4" />
              </button>
            </div>

            <div>
              <label className="text-[11px] font-bold text-slate-500 uppercase">
                Recipient WhatsApp Number (optional — leave blank to pick any contact)
              </label>
              <input
                type="text"
                placeholder="e.g. 923001234567 (with country code)"
                value={shareTargetPhone}
                onChange={(e) => setShareTargetPhone(e.target.value)}
                className="w-full mt-1 px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs"
              />
            </div>

            <div className="rounded-xl bg-slate-50 dark:bg-slate-800/70 p-2.5 max-h-40 overflow-y-auto text-[11px] whitespace-pre-wrap text-slate-700 dark:text-slate-300 border border-slate-200 dark:border-slate-700">
              {sharePayload.whatsappText}
            </div>

            <div className="space-y-2">
              <button
                onClick={() => {
                  triggerBlobDownload(sharePayload.pdfBlob, sharePayload.fileName);
                  showToast(`Saved ${sharePayload.fileName}`);
                }}
                className="w-full py-2.5 rounded-xl bg-violet-600 hover:bg-violet-700 text-white text-xs font-extrabold flex items-center justify-center gap-2"
              >
                <Download className="w-4 h-4" />
                1. Download Official PDF ({sharePayload.fileName.slice(0, 28)}...)
              </button>

              <a
                href={waHref}
                target="_blank"
                rel="noopener noreferrer"
                onClick={() => {
                  triggerBlobDownload(sharePayload.pdfBlob, sharePayload.fileName);
                  showToast('PDF downloaded — opening WhatsApp share!');
                }}
                className="w-full py-2.5 rounded-xl bg-emerald-600 hover:bg-emerald-700 text-white text-xs font-extrabold flex items-center justify-center gap-2"
              >
                <Share2 className="w-4 h-4" />
                2. Download PDF & Open WhatsApp Chat
              </a>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
