import {
  CircleParking,
  ExternalLink,
  MapPin,
  Navigation,
  ShowerHead,
  Star,
  Sun,
  Users,
  Warehouse,
  type LucideIcon,
} from 'lucide-react'
import { Link } from 'react-router'
import type { PitchPageData } from '../../api/pitches'
import { countText, hourText, money, ratingText } from '../../format/formats'

/** Takımdaki kişi sayısı → "7'ye 7" yazısındaki ek */
const playerSuffixes: Record<number, string> = { 5: 'e', 6: 'ya', 7: 'ye', 8: 'e', 9: 'a', 10: 'a', 11: 'e' }

/** Sahanın adı, puanı, özellikleri, adresi ve fiyatları. */
export function PitchInfo({ pitch, reviewsPath }: { pitch: PitchPageData; reviewsPath: string }) {
  const { address, districtName, provinceName, playersPerSide, prices } = pitch
  const mapQuery = encodeURIComponent(`${address}, ${districtName}, ${provinceName}`)
  return (
    <>
      <div>
        <h1 className="pitch-title">{pitch.businessName}</h1>
        <p className="pitch-subtitle">
          {pitch.name} · {districtName}, {provinceName}
        </p>
        {pitch.averageRating === null ? (
          <p className="pitch-rating pitch-note">Henüz puan yok</p>
        ) : (
          <p className="pitch-rating">
            <Star size={16} fill="currentColor" className="star-filled" aria-hidden />
            <strong>{ratingText(pitch.averageRating)}</strong>
            <span aria-hidden>·</span>
            <Link to={reviewsPath} data-testid="rating-link">
              {countText(pitch.reviewCount)} yorum
            </Link>
          </p>
        )}
      </div>
      <ul className="pitch-features" data-testid="features">
        <Feature icon={pitch.covered ? Warehouse : Sun} text={pitch.covered ? 'Kapalı saha' : 'Açık saha'} />
        <Feature icon={Users} text={`${playersPerSide}'${playerSuffixes[playersPerSide] ?? 'e'} ${playersPerSide}`} />
        {pitch.hasShower && <Feature icon={ShowerHead} text="Duş" />}
        {pitch.hasParking && <Feature icon={CircleParking} text="Otopark" />}
      </ul>
      {pitch.description && <p className="pitch-description">{pitch.description}</p>}

      <h2 className="section-title">Adres</h2>
      <div className="card pitch-address">
        <div>
          <MapPin size={18} aria-hidden />
          <address>
            {address}
            <br />
            {districtName} / {provinceName}
          </address>
        </div>
        <a
          href={`https://www.google.com/maps/search/?api=1&query=${mapQuery}`}
          target="_blank"
          rel="noopener noreferrer"
          data-testid="directions"
        >
          <Navigation size={18} aria-hidden />
          <span>Yol tarifi</span>
          <ExternalLink size={16} aria-hidden />
        </a>
      </div>

      <h2 className="section-title">Fiyatlar</h2>
      <div>
        <dl className="card pitch-prices" data-testid="prices">
          <Price label="Hafta içi gündüz" amount={prices.weekdayDay} />
          <Price label="Hafta içi akşam" amount={prices.weekdayEvening} />
          <Price label="Hafta sonu gündüz" amount={prices.weekendDay} />
          <Price label="Hafta sonu akşam" amount={prices.weekendEvening} />
        </dl>
        <p className="pitch-note pitch-price-note">
          Akşam fiyatı başlangıcı: {hourText(prices.eveningStartHour)}. Hafta sonu: cumartesi ve pazar.
        </p>
      </div>
    </>
  )
}

function Feature({ icon: Icon, text }: { icon: LucideIcon; text: string }) {
  return (
    <li>
      <Icon size={15} aria-hidden />
      {text}
    </li>
  )
}

function Price({ label, amount }: { label: string; amount: number }) {
  return (
    <div>
      <dt>{label}</dt>
      <dd>{money(amount)}</dd>
    </div>
  )
}
