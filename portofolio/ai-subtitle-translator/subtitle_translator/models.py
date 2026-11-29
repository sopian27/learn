from pydantic import BaseModel


class Cue(BaseModel):
    id: int
    text: str  # tag sudah diganti placeholder, baris baru "\n"
