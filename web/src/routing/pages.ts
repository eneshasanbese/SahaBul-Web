import {
  Bell,
  Calendar,
  ChartColumn,
  Flag,
  LandPlot,
  LogIn,
  MapPin,
  Store,
  User,
  Users,
  type LucideIcon,
} from 'lucide-react'
import { matchPath } from 'react-router'
import type { Visitor } from './visitor'

/** Sayfa adresleri; mobil uygulamayla aynıdır. Sayfalarda adres metni yazılmaz, buradan alınır. */
export const paths = {
  login: '/login',
  register: '/register',
  passwordReset: '/password-reset',
  invitation: '/invitation',
  account: '/account',
  accountBusiness: '/account/business',
  employees: '/account/employees',
  notifications: '/notifications',
  pitches: '/pitches',
  pitch: '/pitches/:pitchId',
  pitchReviews: '/pitches/:pitchId/reviews',
  bookings: '/bookings',
  booking: '/bookings/:bookingId',
  payment: '/bookings/:bookingId/payment',
  newAd: '/bookings/:bookingId/new-ad',
  ads: '/ads',
  ad: '/ads/:adId',
  business: '/business',
  calendar: '/calendar',
  myPitches: '/my-pitches',
  newPitch: '/my-pitches/new',
  editPitch: '/my-pitches/:pitchId',
  reports: '/reports',
  businesses: '/businesses',
  businessCalendar: '/businesses/:businessId/calendar',
  users: '/users',
  complaints: '/complaints',
}

/** Bir sayfa adresi ve kime açık olduğu. Yetkiyi yine backend denetler; burası yalnız yanlış sayfanın açılmasını önler. */
export interface Page {
  /** docs/05'teki ekran numarası. Birden çok adresi olan ekran listede yinelenir. */
  screen: number
  title: string
  path: string
  visitors: Visitor[]
}

export const pages: Page[] = [
  { screen: 1, title: 'Giriş', path: paths.login, visitors: ['guest'] },
  { screen: 2, title: 'Kayıt', path: paths.register, visitors: ['guest'] },
  { screen: 3, title: 'Parola sıfırlama', path: paths.passwordReset, visitors: ['guest'] },
  { screen: 4, title: 'Daveti kabul et', path: paths.invitation, visitors: ['guest', 'player'] },
  {
    screen: 5,
    title: 'Hesabım',
    path: paths.account,
    visitors: ['player', 'pendingOwner', 'owner', 'employee', 'admin'],
  },
  {
    screen: 6,
    title: 'Bildirimler',
    path: paths.notifications,
    visitors: ['player', 'pendingOwner', 'owner', 'employee'],
  },
  { screen: 7, title: 'Sahalar', path: paths.pitches, visitors: ['guest', 'player'] },
  { screen: 8, title: 'Saha', path: paths.pitch, visitors: ['guest', 'player'] },
  {
    screen: 9,
    title: 'Saha yorumları',
    path: paths.pitchReviews,
    visitors: ['guest', 'player', 'owner', 'employee'],
  },
  { screen: 10, title: 'Ödeme', path: paths.payment, visitors: ['player'] },
  { screen: 11, title: 'Rezervasyonlarım', path: paths.bookings, visitors: ['player'] },
  {
    screen: 12,
    title: 'Rezervasyon',
    path: paths.booking,
    visitors: ['player', 'owner', 'employee', 'admin'],
  },
  { screen: 13, title: 'İlanlar', path: paths.ads, visitors: ['player'] },
  { screen: 14, title: 'İlan', path: paths.ad, visitors: ['player'] },
  { screen: 15, title: 'İlan aç', path: paths.newAd, visitors: ['player'] },
  { screen: 16, title: 'İşletmem', path: paths.business, visitors: ['pendingOwner'] },
  { screen: 16, title: 'İşletmem', path: paths.accountBusiness, visitors: ['owner'] },
  { screen: 17, title: 'Takvim', path: paths.calendar, visitors: ['owner', 'employee'] },
  { screen: 17, title: 'Takvim', path: paths.businessCalendar, visitors: ['admin'] },
  { screen: 18, title: 'Sahalar', path: paths.myPitches, visitors: ['owner', 'employee'] },
  { screen: 19, title: 'Yeni saha', path: paths.newPitch, visitors: ['owner'] },
  { screen: 19, title: 'Saha düzenle', path: paths.editPitch, visitors: ['owner', 'employee'] },
  { screen: 20, title: 'Çalışanlar', path: paths.employees, visitors: ['owner'] },
  { screen: 21, title: 'Raporlar', path: paths.reports, visitors: ['owner'] },
  { screen: 22, title: 'İşletmeler', path: paths.businesses, visitors: ['admin'] },
  { screen: 23, title: 'Kullanıcılar', path: paths.users, visitors: ['admin'] },
  { screen: 24, title: 'Şikâyetler', path: paths.complaints, visitors: ['admin'] },
]

/** Kişinin ilk sayfası; giriş yapınca ve kendisine kapalı bir adres yazınca açılır. */
export const homePaths: Record<Visitor, string> = {
  guest: paths.login,
  player: paths.pitches,
  pendingOwner: paths.business,
  owner: paths.calendar,
  employee: paths.calendar,
  admin: paths.businesses,
}

/** Giriş veya kayıt adresi; bitince `returnTo` sayfası açılır. */
export function withReturnTo(path: string, returnTo: string | null): string {
  return returnTo === null ? path : `${path}?returnTo=${encodeURIComponent(returnTo)}`
}

/** Girişten sonra açılacak sayfa: bu siteye ait ve kişiye açıksa `returnTo`, değilse kişinin ilk sayfası. */
export function pathAfterLogin(visitor: Visitor, returnTo: string | null): string {
  const home = homePaths[visitor]
  if (returnTo === null || !URL.canParse(returnTo, window.location.origin)) return home
  const target = new URL(returnTo, window.location.origin)
  if (target.origin !== window.location.origin) return home
  const allowed = pages.some((page) => page.visitors.includes(visitor) && matchPath(page.path, target.pathname))
  return allowed ? target.pathname + target.search : home
}

export interface MenuItem {
  label: string
  path: string
  icon: LucideIcon
}

const notifications: MenuItem = { label: 'Bildirimler', path: paths.notifications, icon: Bell }
const account: MenuItem = { label: 'Hesabım', path: paths.account, icon: User }
const calendar: MenuItem = { label: 'Takvim', path: paths.calendar, icon: Calendar }
const myPitches: MenuItem = { label: 'Sahalar', path: paths.myPitches, icon: LandPlot }
const pitches: MenuItem = { label: 'Sahalar', path: paths.pitches, icon: MapPin }

export const menus: Record<Visitor, MenuItem[]> = {
  guest: [pitches, { label: 'Giriş yap', path: paths.login, icon: LogIn }],
  player: [
    pitches,
    { label: 'Rezervasyon', path: paths.bookings, icon: Calendar },
    { label: 'İlanlar', path: paths.ads, icon: Users },
    notifications,
    account,
  ],
  pendingOwner: [{ label: 'İşletmem', path: paths.business, icon: Store }, notifications, account],
  owner: [
    calendar,
    myPitches,
    { label: 'Raporlar', path: paths.reports, icon: ChartColumn },
    notifications,
    account,
  ],
  employee: [calendar, myPitches, notifications, account],
  admin: [
    { label: 'İşletmeler', path: paths.businesses, icon: Store },
    { label: 'Kullanıcılar', path: paths.users, icon: Users },
    { label: 'Şikâyetler', path: paths.complaints, icon: Flag },
    account,
  ],
}
