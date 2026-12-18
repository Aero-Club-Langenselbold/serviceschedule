/**
 * Legal pages of the operator of the application, shown in the footer. They are the same for every club: the operator
 * answers for the application, the privacy notice of a club for its events is a setting (club_event_setting).
 */
export const LEGAL_LINKS = [
  { key: 'imprint', url: 'https://ac-langenselbold.de/verein/impressum/' },
  { key: 'privacy', url: 'https://ac-langenselbold.de/verein/datenschutz/' },
  { key: 'contact', url: 'https://ac-langenselbold.de/kontakt/' }
] as const
