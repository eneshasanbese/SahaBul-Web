import type { AdCardData, JoinRequestCardData } from '../../api/ads'
import { BookingCard } from '../../components/BookingCard'
import { paths } from '../../routing/pages'
import { AdTag, feeText, levelTexts, positionTexts, RequestTag } from './adTexts'

/** İlan kartı: maç ve aranan oyuncular. `own`: kişinin kendi ilanı; durumu ve bekleyen istekleri de yazar. */
export function AdCard({ ad, own = false }: { ad: AdCardData; own?: boolean }) {
  return (
    <BookingCard
      businessName={ad.businessName}
      pitchName={ad.pitchName}
      districtName={ad.districtName}
      startsAt={ad.startsAt}
      link={{ to: `${paths.ads}/${ad.id}` }}
      tag={own ? <AdTag status={ad.status} /> : undefined}
      extra={
        own && ad.pendingRequestCount ? (
          <span className="ad-card-requests">{ad.pendingRequestCount} istek</span>
        ) : undefined
      }
      testId={`ad-${ad.id}`}
    >
      {ad.positions.map((row) => (
        <p key={row.id} className={row.openCount === 0 ? 'ad-card-row ad-card-row-full' : 'ad-card-row'}>
          <strong>{positionTexts[row.position]}</strong>
          <span>· {levelTexts[row.level]}</span>
          <strong>{row.openCount === 0 ? 'Doldu' : `${row.openCount} yer · ${feeText(row.feePerPerson)}`}</strong>
        </p>
      ))}
    </BookingCard>
  )
}

/** Gönderilen isteğin kartı; ilanı açar. */
export function RequestCard({ request }: { request: JoinRequestCardData }) {
  return (
    <BookingCard
      businessName={request.businessName}
      pitchName={request.pitchName}
      districtName={request.districtName}
      startsAt={request.startsAt}
      link={{ to: `${paths.ads}/${request.adId}` }}
      testId={`request-${request.id}`}
    >
      <div className="ad-card-row">
        <span>İsteğin:</span>
        <strong>{positionTexts[request.position]}</strong>
        <span>· {levelTexts[request.level]}</span>
        <RequestTag status={request.status} matchCancelled={request.matchCancelled} />
      </div>
    </BookingCard>
  )
}
