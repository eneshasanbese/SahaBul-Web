import type { ReactNode } from 'react'
import { Navigate, Route, Routes } from 'react-router'
import { Layout } from './components/Layout'
import { AccountPage } from './pages/account/AccountPage'
import { InvitationPage } from './pages/account/InvitationPage'
import { LoginPage } from './pages/account/LoginPage'
import { PasswordResetPage } from './pages/account/PasswordResetPage'
import { RegisterPage } from './pages/account/RegisterPage'
import { AdDetailPage } from './pages/ads/AdDetailPage'
import { AdsPage } from './pages/ads/AdsPage'
import { NewAdPage } from './pages/ads/NewAdPage'
import { BookingsPage } from './pages/bookings/BookingsPage'
import { BusinessPage } from './pages/business/BusinessPage'
import { BusinessesPage } from './pages/businesses/BusinessesPage'
import { CalendarPage } from './pages/calendar/CalendarPage'
import { ComingSoonPage } from './pages/ComingSoonPage'
import { EmployeesPage } from './pages/employees/EmployeesPage'
import { EditPitchPage } from './pages/myPitches/EditPitchPage'
import { MyPitchesPage } from './pages/myPitches/MyPitchesPage'
import { NewPitchPage } from './pages/myPitches/NewPitchPage'
import { NotFoundPage } from './pages/NotFoundPage'
import { PaymentPage } from './pages/payment/PaymentPage'
import { PitchPage } from './pages/pitch/PitchPage'
import { PitchReviewsPage } from './pages/reviews/PitchReviewsPage'
import { SearchPage } from './pages/search/SearchPage'
import { ComplaintsPage } from './pages/complaints/ComplaintsPage'
import { ReportsPage } from './pages/reports/ReportsPage'
import { UsersPage } from './pages/users/UsersPage'
import { homePaths, pages, paths } from './routing/pages'
import { PageGate } from './routing/PageGate'
import { visitorOf } from './routing/visitor'
import { useSession } from './session/SessionProvider'

/** Sayfa adresi → içeriği. Burada olmayan sayfanın yerinde "hazırlanıyor" yazar. */
const contents: Record<string, ReactNode> = {
  [paths.login]: <LoginPage />,
  [paths.register]: <RegisterPage />,
  [paths.passwordReset]: <PasswordResetPage />,
  [paths.invitation]: <InvitationPage />,
  [paths.account]: <AccountPage />,
  [paths.employees]: <EmployeesPage />,
  [paths.pitches]: <SearchPage />,
  [paths.pitch]: <PitchPage />,
  [paths.pitchReviews]: <PitchReviewsPage />,
  // İki adres tek sayfadır; geniş ekranda liste ve ayrıntı yan yana durur
  [paths.bookings]: <BookingsPage />,
  [paths.booking]: <BookingsPage />,
  [paths.payment]: <PaymentPage />,
  [paths.ads]: <AdsPage />,
  [paths.ad]: <AdDetailPage />,
  [paths.newAd]: <NewAdPage />,
  [paths.calendar]: <CalendarPage />,
  // İki adres tek sayfadır: onaydan önce menüden, onaydan sonra Hesabım'dan açılır
  [paths.business]: <BusinessPage />,
  [paths.accountBusiness]: <BusinessPage />,
  [paths.myPitches]: <MyPitchesPage />,
  [paths.newPitch]: <NewPitchPage />,
  [paths.editPitch]: <EditPitchPage />,
  [paths.businesses]: <BusinessesPage />,
  [paths.businessCalendar]: <CalendarPage />,
  [paths.reports]: <ReportsPage />,
  [paths.users]: <UsersPage />,
  [paths.complaints]: <ComplaintsPage />,
}

export function App() {
  const { user } = useSession()
  return (
    <Routes>
      <Route element={<Layout />}>
        <Route index element={<Navigate to={homePaths[visitorOf(user)]} replace />} />
        {pages.map((page) => (
          <Route
            key={page.path}
            path={page.path}
            element={<PageGate page={page}>{contents[page.path] ?? <ComingSoonPage title={page.title} />}</PageGate>}
          />
        ))}
        <Route path="*" element={<NotFoundPage />} />
      </Route>
    </Routes>
  )
}
