export type Me = {
  id: string;
  loginId: string;
  displayName: string;
  nickname: string | null;
  coupleId: string | null;
  csrfToken: string;
};

export type Member = {
  userId: string;
  nickname: string;
  displayName: string;
};

export type Couple = {
  id: string;
  displayName: string | null;
  relationshipStartedOn: string | null;
  daysTogether: number | null;
  daysUntilStart: number | null;
  timezone: string;
  placeGroupRadiusMeters: number | null;
  home: { latitude: number; longitude: number; label: string | null } | null;
  hasProfileImage: boolean;
  members: Member[];
};

export type Upcoming = {
  source: "SYSTEM" | "CUSTOM";
  kind: string;
  title: string;
  occursOn: string;
  daysUntil: number;
  id: string | null;
};

export type Anniversary = {
  id: string;
  kind: "BIRTHDAY" | "CUSTOM";
  title: string;
  recurrence: "YEARLY" | "ONCE";
  month: number | null;
  day: number | null;
  occursOn: string | null;
  subjectUserId: string | null;
  notifyEnabled: boolean;
};

export type PhotoCard = {
  id: string;
  status: string;
  takenOn: string | null;
  countedOn: string;
  caption: string | null;
  hasThumbnail: boolean;
  likeCount: number;
  likedByMe: boolean;
};

export type PhotoDetail = PhotoCard & {
  originalFilename: string;
  byteSize: number;
  mimeType: string;
  takenAtLocal: string | null;
  takenSource: string;
  latitude: number | null;
  longitude: number | null;
  gpsSource: string;
  placeId: string | null;
  cameraMake: string | null;
  cameraModel: string | null;
  width: number | null;
  height: number | null;
  uploadedAt: string;
  processingError: string | null;
};

export type MonthStats = {
  year: number;
  month: number;
  photoCount: number;
  dateCount: number;
  placeCount: number;
  previousPhotoCount: number;
  previousDateCount: number;
  coverPhotoId: string | null;
  coverPinned: boolean;
};

export type PickCard = {
  slot: string;
  photoId: string;
  memoryId: string | null;
  takenOn: string | null;
  caption: string | null;
};

export type Home = {
  couple: Couple | null;
  nextAnniversary: Upcoming | null;
  recentPhotos: PhotoCard[];
  monthStats: MonthStats | null;
  picks: PickCard[];
  nextRecap: null;
};

export type MemoryCard = {
  id: string;
  title: string;
  memoryDate: string;
  coverPhotoId: string | null;
  likeCount: number;
  likedByMe: boolean;
};

export type MemoryDetail = MemoryCard & {
  body: string | null;
  photoIds: string[];
  tags: string[];
  places?: { id: string; name: string }[];
};

export type ApiError = Error & {
  code?: string;
  fields?: { name: string; message: string }[];
  photoId?: string;
};
